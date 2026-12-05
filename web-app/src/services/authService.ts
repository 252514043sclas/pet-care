import { apiClient } from '@/services/apiClient'
import type { ApiResponse, AuthPayload, MePayload, User } from '@/types/api'

export interface LoginRequest {
  email: string
  password: string
}

export interface RegisterRequest {
  name: string
  email: string
  password: string
  device_name?: string
}

export interface UpdateProfileRequest {
  name?: string
  email?: string
}

export interface ChangePasswordRequest {
  current_password: string
  new_password: string
}

export const authService = {
  async login(payload: LoginRequest): Promise<AuthPayload> {
    const res = await apiClient.post<ApiResponse<AuthPayload>>('/auth/login', payload)
    if (!res.data.success || !res.data.data) {
      throw new Error(res.data.message || 'Login failed')
    }
    return res.data.data
  },

  async register(payload: RegisterRequest): Promise<AuthPayload> {
    const res = await apiClient.post<ApiResponse<AuthPayload>>('/auth/register', {
      ...payload,
      device_name: payload.device_name ?? 'Web Browser',
    })
    if (!res.data.success || !res.data.data) {
      throw new Error(res.data.message || 'Registration failed')
    }
    return res.data.data
  },

  async forgotPassword(email: string): Promise<string> {
    const res = await apiClient.post<ApiResponse<{ email: string }>>('/auth/forgot-password', { email })
    return res.data.message || 'Password reset request processed.'
  },

  async me(): Promise<MePayload> {
    const res = await apiClient.get<ApiResponse<MePayload>>('/auth/me')
    if (!res.data.success || !res.data.data) {
      throw new Error(res.data.message || 'Failed to load user profile')
    }
    return res.data.data
  },

  async updateProfile(payload: UpdateProfileRequest): Promise<User> {
    const res = await apiClient.put<ApiResponse<User>>('/auth/profile', payload)
    if (!res.data.success || !res.data.data) {
      throw new Error(res.data.message || 'Failed to update profile')
    }
    return res.data.data
  },

  async changePassword(payload: ChangePasswordRequest): Promise<void> {
    const res = await apiClient.put<ApiResponse<null>>('/auth/password', payload)
    if (!res.data.success) {
      throw new Error(res.data.message || 'Failed to change password')
    }
  },

  async uploadAvatar(imageBase64: string): Promise<{ avatar_url: string }> {
    const res = await apiClient.post<ApiResponse<{ avatar_url: string }>>('/auth/avatar', {
      image_base64: imageBase64,
    })
    if (!res.data.success || !res.data.data) {
      throw new Error(res.data.message || 'Failed to upload avatar')
    }
    return res.data.data
  },

  async logout(): Promise<void> {
    await apiClient.post<ApiResponse<null>>('/auth/logout')
  },
}
