import axios, { AxiosError } from 'axios'
import { STORAGE_KEYS } from '@/store/storageKeys'
import type { ApiResponse } from '@/types/api'
import { env } from '@/utils/env'

let unauthorizedHandler: (() => void) | null = null

export function setUnauthorizedHandler(handler: (() => void) | null) {
  unauthorizedHandler = handler
}

export const apiClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: 30_000,
  headers: {
    Accept: 'application/json',
    'Content-Type': 'application/json',
  },
})

apiClient.interceptors.request.use((config) => {
  const token = localStorage.getItem(STORAGE_KEYS.AUTH_TOKEN)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  if (config.data instanceof FormData) {
    delete config.headers['Content-Type']
  }
  return config
})

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ApiResponse<unknown>>) => {
    if (error.response?.status === 401) {
      const url = error.config?.url ?? ''
      const isAuthEndpoint = url.includes('/auth/login') || url.includes('/auth/register')
      if (!isAuthEndpoint) {
        localStorage.removeItem(STORAGE_KEYS.AUTH_TOKEN)
        unauthorizedHandler?.()
      }
    }
    return Promise.reject(error)
  },
)

export function getApiErrorMessage(err: unknown, fallback = 'Request failed'): string {
  if (axios.isAxiosError(err)) {
    const data = err.response?.data as ApiResponse<Record<string, string[]>> | undefined
    if (data?.message) {
      if (data.data && typeof data.data === 'object') {
        const firstField = Object.values(data.data)[0]
        if (Array.isArray(firstField) && firstField[0]) {
          return firstField[0]
        }
      }
      return data.message
    }
    if (err.message) return err.message
  }
  if (err instanceof Error) return err.message
  return fallback
}
