import { apiClient } from '@/services/apiClient'
import type { ApiResponse, Pet, User } from '@/types/api'

export interface DashboardData {
  user: User
  active_pet: Pet | null
  today_schedule: Array<{
    id: string
    title: string
    time: string
    type: 'meal' | 'reminder'
    is_completed: boolean
  }>
  diet_summary: {
    consumed_calories: number
    target_calories: number
    remaining_calories: number
    progress_ratio: number
    progress_percentage: number
    has_schedule: boolean
    message: string
    label: string
  }
}

export const dashboardService = {
  async getDashboard(): Promise<DashboardData> {
    const res = await apiClient.get<ApiResponse<DashboardData>>('/dashboard')
    if (!res.data.success || !res.data.data) {
      throw new Error(res.data.message || 'Failed to load dashboard')
    }
    return res.data.data
  },
}
