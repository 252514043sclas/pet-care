import { apiClient } from '@/services/apiClient'
import type { ApiResponse } from '@/types/api'

export interface DietSummary {
  pet_id: number | null
  consumed_calories: number
  target_calories: number
  remaining_calories: number
  progress: number
  progress_ratio: number
  progress_percentage: number
  has_schedule: boolean
  message: string
  label: string
}

export interface MealSchedule {
  id: number
  pet_id: number
  meal_name: string
  scheduled_time: string
  food_name?: string | null
  food_quantity?: string | null
  meal_description: string
  instructions?: string | null
  calories: number
  is_reminder_enabled: number | boolean
}

export interface MealEntry {
  id: number
  pet_id: number
  pet_name?: string
  pet_species?: string
  food_item: string
  portion_size: string
  portion_quantity?: number
  portion_unit?: string
  calories?: number | null
  safety_status: 'SAFE' | 'TOXIC' | 'UNKNOWN'
  safety_warning?: string | null
  meal_date?: string | null
  meal_time: string
  created_at?: string | null
}

export const dietService = {
  async summary(petId?: number): Promise<DietSummary> {
    const res = await apiClient.get<ApiResponse<DietSummary>>('/diet/summary', {
      params: petId ? { pet_id: petId } : undefined,
    })
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to load diet summary')
    return res.data.data
  },

  async analyzeFood(payload: {
    food_name: string
    portion_quantity: number
    portion_unit: string
    species?: string
    pet_id?: number
  }): Promise<Record<string, unknown>> {
    const res = await apiClient.post<ApiResponse<Record<string, unknown>>>('/diet/analyze-food', payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Food analysis failed')
    return res.data.data
  },

  async getSchedule(petId?: number): Promise<MealSchedule[]> {
    const res = await apiClient.get<ApiResponse<MealSchedule[]>>('/diet/schedule', {
      params: petId ? { pet_id: petId } : undefined,
    })
    return res.data.data ?? []
  },

  async createSchedule(payload: Partial<MealSchedule>): Promise<MealSchedule> {
    const res = await apiClient.post<ApiResponse<MealSchedule>>('/diet/schedule', payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to create schedule')
    return res.data.data
  },

  async updateSchedule(id: number, payload: Partial<MealSchedule>): Promise<MealSchedule> {
    const res = await apiClient.put<ApiResponse<MealSchedule>>(`/diet/schedule/${id}`, payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to update schedule')
    return res.data.data
  },

  async deleteSchedule(id: number): Promise<void> {
    await apiClient.delete(`/diet/schedule/${id}`)
  },

  async toggleScheduleReminder(id: number): Promise<MealSchedule> {
    const res = await apiClient.post<ApiResponse<MealSchedule>>(`/diet/schedule/${id}/toggle-reminder`)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to toggle reminder')
    return res.data.data
  },

  async getMeals(petId?: number): Promise<MealEntry[]> {
    const res = await apiClient.get<ApiResponse<MealEntry[]>>('/diet/meals', {
      params: petId ? { pet_id: petId } : undefined,
    })
    return res.data.data ?? []
  },

  async logMeal(payload: Partial<MealEntry>): Promise<MealEntry> {
    const res = await apiClient.post<ApiResponse<MealEntry>>('/diet/meals', payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to log meal')
    return res.data.data
  },

  async updateMeal(id: number, payload: Partial<MealEntry>): Promise<MealEntry> {
    const res = await apiClient.put<ApiResponse<MealEntry>>(`/diet/meals/${id}`, payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to update meal')
    return res.data.data
  },

  async deleteMeal(id: number): Promise<void> {
    await apiClient.delete(`/diet/meals/${id}`)
  },
}
