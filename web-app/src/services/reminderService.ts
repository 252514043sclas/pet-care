import { apiClient } from '@/services/apiClient'
import type { ApiResponse } from '@/types/api'

export interface VaccinationItem {
  id?: number
  vaccine_id?: number
  pet_id: number
  pet_name?: string
  vaccine_name: string
  vaccination_date: string
  next_due_date: string
  reminder_date?: string | null
  reminder_time?: string | null
  notification_enabled: boolean
  status?: string
}

export interface MedicationItem {
  id: number
  pet_id: number
  pet_name?: string
  medicine_name: string
  dosage: string
  frequency: string
  scheduled_time: string
  additional_times?: string | null
  start_date: string
  end_date?: string | null
  status: string
  is_active: boolean | number
  notification_enabled: boolean
}

export interface AppointmentItem {
  id: number
  pet_id: number
  pet_name?: string
  appointment_type: string
  title: string
  clinic_or_vet?: string | null
  clinic_address?: string | null
  appointment_date: string
  appointment_time: string
  status: string
  remind_before_minutes: number
  notification_enabled: boolean
}

export const reminderService = {
  async getEligibleAll(): Promise<Record<string, unknown>> {
    const res = await apiClient.get<ApiResponse<Record<string, unknown>>>('/reminders/eligible/all')
    return res.data.data ?? {}
  },

  async listVaccinations(): Promise<VaccinationItem[]> {
    const res = await apiClient.get<ApiResponse<VaccinationItem[]>>('/vaccinations')
    return res.data.data ?? []
  },

  async createVaccination(payload: Partial<VaccinationItem>): Promise<VaccinationItem> {
    const res = await apiClient.post<ApiResponse<VaccinationItem | { vaccine: VaccinationItem }>>(
      '/vaccinations',
      payload,
    )
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to save vaccination')
    return 'vaccine' in res.data.data ? res.data.data.vaccine : res.data.data
  },

  async updateVaccination(id: number, payload: Partial<VaccinationItem>): Promise<VaccinationItem> {
    const res = await apiClient.put<ApiResponse<VaccinationItem>>(`/vaccinations/${id}`, payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to update vaccination')
    return res.data.data
  },

  async deleteVaccination(id: number): Promise<void> {
    await apiClient.delete(`/vaccinations/${id}`)
  },

  async listMedications(): Promise<MedicationItem[]> {
    const res = await apiClient.get<ApiResponse<MedicationItem[]>>('/medications')
    return res.data.data ?? []
  },

  async createMedication(petId: number, payload: Partial<MedicationItem>): Promise<MedicationItem> {
    const res = await apiClient.post<ApiResponse<MedicationItem>>(`/pets/${petId}/medications`, payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to save medication')
    return res.data.data
  },

  async updateMedication(id: number, payload: Partial<MedicationItem>): Promise<MedicationItem> {
    const res = await apiClient.put<ApiResponse<MedicationItem>>(`/medications/${id}`, payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to update medication')
    return res.data.data
  },

  async updateMedicationStatus(id: number, status: string): Promise<void> {
    await apiClient.patch(`/medications/${id}/status`, { status })
  },

  async deleteMedication(id: number): Promise<void> {
    await apiClient.delete(`/medications/${id}`)
  },

  async listAppointments(): Promise<AppointmentItem[]> {
    const res = await apiClient.get<ApiResponse<AppointmentItem[]>>('/appointments')
    return res.data.data ?? []
  },

  async createAppointment(payload: Partial<AppointmentItem>): Promise<AppointmentItem> {
    const res = await apiClient.post<ApiResponse<AppointmentItem>>('/appointments', payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to save appointment')
    return res.data.data
  },

  async updateAppointment(id: number, payload: Partial<AppointmentItem>): Promise<AppointmentItem> {
    const res = await apiClient.put<ApiResponse<AppointmentItem>>(`/appointments/${id}`, payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to update appointment')
    return res.data.data
  },

  async updateAppointmentStatus(id: number, status: string): Promise<void> {
    await apiClient.patch(`/appointments/${id}/status`, { status })
  },

  async deleteAppointment(id: number): Promise<void> {
    await apiClient.delete(`/appointments/${id}`)
  },
}
