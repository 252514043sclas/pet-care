import { apiClient } from '@/services/apiClient'
import type { ApiResponse } from '@/types/api'

export interface GroomingReminder {
  id: number
  pet_id: number
  pet_name?: string
  pet_species?: string
  activity: string
  reminder_date: string
  reminder_time: string
  notification_enabled: boolean
  status: 'Scheduled' | 'Completed'
}

export interface CareReminder {
  id: number
  pet_id: number
  title: string
  reminder_time: string
  category: string
  notify_push: number | boolean
  is_completed: number | boolean
}

export interface GroomingGuide {
  id: number
  title: string
  category: string
  steps: string
}

export const groomingService = {
  async listGroomingReminders(params?: { pet_id?: number; status?: string }): Promise<GroomingReminder[]> {
    const res = await apiClient.get<ApiResponse<GroomingReminder[]>>('/grooming/reminders', { params })
    return res.data.data ?? []
  },

  async createGroomingReminder(payload: Partial<GroomingReminder>): Promise<GroomingReminder> {
    const res = await apiClient.post<ApiResponse<GroomingReminder>>('/grooming/reminders', payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to create grooming reminder')
    return res.data.data
  },

  async updateGroomingReminder(id: number, payload: Partial<GroomingReminder>): Promise<GroomingReminder> {
    const res = await apiClient.put<ApiResponse<GroomingReminder>>(`/grooming/reminders/${id}`, payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to update grooming reminder')
    return res.data.data
  },

  async updateGroomingStatus(id: number, status: 'Scheduled' | 'Completed'): Promise<GroomingReminder> {
    const res = await apiClient.patch<ApiResponse<GroomingReminder>>(`/grooming/reminders/${id}/status`, { status })
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to update status')
    return res.data.data
  },

  async deleteGroomingReminder(id: number): Promise<void> {
    await apiClient.delete(`/grooming/reminders/${id}`)
  },

  async getGroomingGuides(): Promise<GroomingGuide[]> {
    const res = await apiClient.get<ApiResponse<GroomingGuide[]>>('/grooming/guides')
    return res.data.data ?? []
  },

  async listCareReminders(): Promise<CareReminder[]> {
    const res = await apiClient.get<ApiResponse<CareReminder[]>>('/reminders')
    return res.data.data ?? []
  },

  async createCareReminder(payload: Partial<CareReminder>): Promise<CareReminder> {
    const res = await apiClient.post<ApiResponse<CareReminder>>('/reminders', payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to create reminder')
    return res.data.data
  },

  async toggleCareReminder(id: number): Promise<CareReminder> {
    const res = await apiClient.put<ApiResponse<CareReminder>>(`/reminders/${id}/toggle`)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to toggle reminder')
    return res.data.data
  },

  async deleteCareReminder(id: number): Promise<void> {
    await apiClient.delete(`/reminders/${id}`)
  },
}
