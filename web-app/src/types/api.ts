export interface ApiResponse<T> {
  success: boolean
  message: string
  data: T | null
}

export interface SystemHealthStatus {
  status: string
  database?: string
  ai_service?: {
    status?: string
    model?: string
    model_loaded?: boolean
  }
}

export interface User {
  id: number
  name: string
  email: string
  avatar_url?: string | null
  created_at?: string
}

export interface Pet {
  id: number
  user_id: number
  name: string
  species: string
  breed: string
  age_years: string
  weight_kg: number | string
  target_weight_kg?: number | string | null
  gender: string
  microchip_id?: string | null
  health_score?: number | null
  vaccination_status?: string
  image_url?: string | null
  is_active: number | boolean
}

export interface AuthPayload {
  token: string
  user: User
  active_pet: Pet | null
}

export interface MePayload {
  user: User
  pets: Pet[]
}

export type ThemeMode = 'system' | 'light' | 'dark'
export type FontSize = 'small' | 'normal' | 'large'

export interface UserPreferences {
  user_id?: number
  notif_vaccination: boolean
  notif_medication: boolean
  notif_appointments: boolean
  theme_mode: ThemeMode
  font_size: FontSize
}
