import { apiClient } from '@/services/apiClient'
import type { ApiResponse } from '@/types/api'

export const supportService = {
  async submitReport(payload: { category: string; subject: string; description: string }): Promise<void> {
    const res = await apiClient.post<ApiResponse<unknown>>('/support/report', payload)
    if (!res.data.success) {
      throw new Error(res.data.message || 'Failed to submit support ticket')
    }
  },
}
