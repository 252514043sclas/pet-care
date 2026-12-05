import { apiClient } from '@/services/apiClient'
import type { ApiResponse, UserPreferences } from '@/types/api'

export const preferenceService = {
  async get(): Promise<UserPreferences> {
    const res = await apiClient.get<ApiResponse<UserPreferences>>('/user/preferences')
    if (!res.data.success || !res.data.data) {
      throw new Error(res.data.message || 'Failed to load preferences')
    }
    return res.data.data
  },

  async update(partial: Partial<UserPreferences>): Promise<UserPreferences> {
    const res = await apiClient.put<ApiResponse<UserPreferences>>('/user/preferences', partial)
    if (!res.data.success || !res.data.data) {
      throw new Error(res.data.message || 'Failed to update preferences')
    }
    return res.data.data
  },
}
