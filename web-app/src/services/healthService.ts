import { apiClient } from '@/services/apiClient'
import type { ApiResponse } from '@/types/api'

export interface HealthScoreReport {
  score: number | null
  has_sufficient_data: boolean
  status_label: string
  total_records: number
  breakdown: Array<{ factor: string; impact: number; description: string }>
  health_records: HealthRecord[]
}

export interface HealthRecord {
  id: number
  pet_id: number
  record_type: string
  title: string
  description?: string | null
  severity: string
  recorded_date: string
  vet_name?: string | null
  notes?: string | null
}

export interface ConditionGuide {
  id: number
  condition_name: string
  species: string
  severity: string
  description: string
  causes?: string
  interim_steps?: string[]
  vet_warning?: string
  badge?: string
}

export const healthService = {
  async getConditions(): Promise<ConditionGuide[]> {
    const res = await apiClient.get<ApiResponse<ConditionGuide[]>>('/health/conditions')
    return res.data.data ?? []
  },

  async getConditionDetail(id: number): Promise<ConditionGuide> {
    const res = await apiClient.get<ApiResponse<ConditionGuide>>(`/health/conditions/${id}`)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Condition not found')
    return res.data.data
  },

  async getSavedReports(): Promise<Array<Record<string, unknown>>> {
    const res = await apiClient.get<ApiResponse<Array<Record<string, unknown>>>>('/health/reports')
    return res.data.data ?? []
  },

  async saveReport(payload: { pet_id?: number; report_title: string; report_data?: unknown }): Promise<void> {
    await apiClient.post('/health/reports/save', payload)
  },

  async getHealthScore(petId: number): Promise<HealthScoreReport> {
    const res = await apiClient.get<ApiResponse<HealthScoreReport>>(`/pets/${petId}/health-score`)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to load health score')
    return res.data.data
  },

  async getHealthRecords(petId: number): Promise<HealthRecord[]> {
    const res = await apiClient.get<ApiResponse<HealthRecord[]>>(`/pets/${petId}/health-records`)
    return res.data.data ?? []
  },

  async addHealthRecord(petId: number, payload: Partial<HealthRecord>): Promise<HealthRecord> {
    const res = await apiClient.post<ApiResponse<HealthRecord | { record: HealthRecord }>>(
      `/pets/${petId}/health-records`,
      payload,
    )
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to add record')
    return 'record' in res.data.data ? res.data.data.record : res.data.data
  },

  async updateHealthRecord(petId: number, recordId: number, payload: Partial<HealthRecord>): Promise<HealthRecord> {
    const res = await apiClient.put<ApiResponse<HealthRecord | { record: HealthRecord }>>(
      `/pets/${petId}/health-records/${recordId}`,
      payload,
    )
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to update record')
    return 'record' in res.data.data ? res.data.data.record : res.data.data
  },

  async deleteHealthRecord(petId: number, recordId: number): Promise<void> {
    await apiClient.delete(`/pets/${petId}/health-records/${recordId}`)
  },
}
