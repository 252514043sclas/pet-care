import { apiClient } from '@/services/apiClient'
import type { ApiResponse, Pet } from '@/types/api'

export interface CreatePetRequest {
  name: string
  species: string
  breed: string
  age_years: string
  weight_kg: number
  gender?: string
  microchip_id?: string | null
  vaccination_status?: string
  image_base64?: string
}

export interface WeightEntry {
  id: number
  pet_id: number
  weight_kg: number
  recorded_date: string
  notes?: string | null
}

export interface WeightOverview {
  current_weight: number
  target_weight: number | null
  status: string
  history: WeightEntry[]
}

export const petService = {
  async list(): Promise<Pet[]> {
    const res = await apiClient.get<ApiResponse<Pet[]>>('/pets')
    if (!res.data.success) {
      throw new Error(res.data.message || 'Failed to load pets')
    }
    return res.data.data ?? []
  },

  async get(petId: number): Promise<Pet> {
    const res = await apiClient.get<ApiResponse<Pet>>(`/pets/${petId}`)
    if (!res.data.success || !res.data.data) {
      throw new Error(res.data.message || 'Pet not found')
    }
    return res.data.data
  },

  async create(payload: CreatePetRequest): Promise<Pet> {
    const res = await apiClient.post<ApiResponse<Pet>>('/pets', payload)
    if (!res.data.success || !res.data.data) {
      throw new Error(res.data.message || 'Failed to create pet')
    }
    return res.data.data
  },

  async update(petId: number, payload: Partial<Pet> & { image_base64?: string }): Promise<Pet> {
    const res = await apiClient.put<ApiResponse<Pet>>(`/pets/${petId}`, payload)
    if (!res.data.success || !res.data.data) {
      throw new Error(res.data.message || 'Failed to update pet')
    }
    return res.data.data
  },

  async setActive(petId: number): Promise<Pet> {
    return this.update(petId, { is_active: 1 })
  },

  async remove(petId: number): Promise<void> {
    const res = await apiClient.delete<ApiResponse<null>>(`/pets/${petId}`)
    if (!res.data.success) {
      throw new Error(res.data.message || 'Failed to delete pet')
    }
  },

  async uploadPhoto(petId: number, imageBase64: string): Promise<{ image_url: string }> {
    const res = await apiClient.post<ApiResponse<{ image_url: string }>>(`/pets/${petId}/photo`, {
      image_base64: imageBase64,
    })
    if (!res.data.success || !res.data.data) {
      throw new Error(res.data.message || 'Failed to upload pet photo')
    }
    return res.data.data
  },

  async getWeights(petId: number): Promise<WeightOverview> {
    const res = await apiClient.get<ApiResponse<WeightOverview>>(`/pets/${petId}/weights`)
    return (
      res.data.data ?? {
        current_weight: 0,
        target_weight: null,
        status: 'No Data',
        history: [],
      }
    )
  },

  async addWeight(petId: number, payload: { weight_kg: number; recorded_date: string; notes?: string }): Promise<WeightEntry> {
    const res = await apiClient.post<ApiResponse<WeightEntry>>(`/pets/${petId}/weights`, payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to add weight')
    return res.data.data
  },

  async updateWeight(petId: number, weightId: number, payload: Partial<WeightEntry>): Promise<WeightEntry> {
    const res = await apiClient.put<ApiResponse<WeightEntry>>(`/pets/${petId}/weights/${weightId}`, payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to update weight')
    return res.data.data
  },

  async deleteWeight(petId: number, weightId: number): Promise<void> {
    await apiClient.delete(`/pets/${petId}/weights/${weightId}`)
  },

  async updateTargetWeight(petId: number, targetWeightKg: number): Promise<Pet> {
    const res = await apiClient.put<ApiResponse<Pet>>(`/pets/${petId}/target-weight`, {
      target_weight_kg: targetWeightKg,
    })
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to update target weight')
    return res.data.data
  },
}
