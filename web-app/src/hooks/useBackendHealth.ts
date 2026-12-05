import { useEffect, useState } from 'react'
import { apiClient } from '@/services/apiClient'
import type { ApiResponse, SystemHealthStatus } from '@/types/api'

interface BackendHealthState {
  loading: boolean
  status: SystemHealthStatus | null
  error: string | null
}

export function useBackendHealth(): BackendHealthState {
  const [state, setState] = useState<BackendHealthState>({
    loading: true,
    status: null,
    error: null,
  })

  useEffect(() => {
    let active = true

    apiClient
      .get<ApiResponse<SystemHealthStatus>>('/health-check')
      .then((res) => {
        if (!active) return
        setState({
          loading: false,
          status: res.data?.data ?? null,
          error: null,
        })
      })
      .catch((err: unknown) => {
        if (!active) return
        const message = err instanceof Error ? err.message : 'Unable to reach backend API'
        setState({
          loading: false,
          status: null,
          error: message,
        })
      })

    return () => {
      active = false
    }
  }, [])

  return state
}
