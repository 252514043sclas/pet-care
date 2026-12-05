import { apiClient } from '@/services/apiClient'
import { STORAGE_KEYS } from '@/store/storageKeys'
import type { ApiResponse, SystemHealthStatus } from '@/types/api'
import { env } from '@/utils/env'

export interface ChatConversation {
  id: number
  pet_id?: number | null
  title: string
  language: string
  message_count?: number
  last_message?: string | null
  last_message_at?: string | null
  messages?: ChatMessage[]
}

export interface ChatMessage {
  id: number
  conversation_id?: number | null
  sender: 'user' | 'assistant'
  message: string
  image_url?: string | null
  message_type?: string
  sources?: Array<{ title: string; url: string; source: string }>
  analysis_metadata?: Record<string, string> | null
  created_at?: string
}

export interface SearchResultItem {
  title: string
  url: string
  snippet?: string
  source: string
}

export interface SearchResponse {
  query: string
  total_results: number
  results: SearchResultItem[]
  trusted_sources_included: boolean
}

export interface NutritionResponse {
  message: string
  message_id: number
  user_message_id: number
  pet?: Record<string, unknown> | null
  timestamp: string
}

export interface StreamCallbacks {
  onStatus?: (message: string) => void
  onDelta?: (text: string) => void
}

async function executeSse(
  endpoint: string,
  body: Record<string, unknown>,
  callbacks: StreamCallbacks,
): Promise<Record<string, unknown>> {
  const token = localStorage.getItem(STORAGE_KEYS.AUTH_TOKEN)
  const res = await fetch(`${env.apiBaseUrl}${endpoint}`, {
    method: 'POST',
    headers: {
      Accept: 'text/event-stream',
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify(body),
  })

  if (!res.ok || !res.body) {
    throw new Error(`AI request failed (${res.status})`)
  }

  const reader = res.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let doneData: Record<string, unknown> | null = null

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const lines = buffer.split('\n')
    buffer = lines.pop() ?? ''

    for (const line of lines) {
      const trimmed = line.trim()
      if (!trimmed.startsWith('data:')) continue
      const jsonText = trimmed.slice(5).trim()
      if (!jsonText) continue
      const evt = JSON.parse(jsonText) as {
        type?: string
        message?: string
        text?: string
        data?: Record<string, unknown>
      }
      if (evt.type === 'status' && evt.message) callbacks.onStatus?.(evt.message)
      if (evt.type === 'delta' && evt.text) callbacks.onDelta?.(evt.text)
      if (evt.type === 'error') throw new Error(evt.message || 'AI streaming error')
      if (evt.type === 'done' && evt.data) doneData = evt.data
    }
  }

  if (!doneData) {
    throw new Error('AI response stream ended unexpectedly')
  }
  return doneData
}

export const chatService = {
  async healthCheck(): Promise<SystemHealthStatus | null> {
    const res = await apiClient.get<ApiResponse<SystemHealthStatus>>('/health-check')
    return res.data.data
  },

  async listConversations(): Promise<ChatConversation[]> {
    const res = await apiClient.get<ApiResponse<ChatConversation[]>>('/chat/conversations')
    return res.data.data ?? []
  },

  async createConversation(payload: {
    pet_id?: number | null
    title?: string
    language?: 'english' | 'tamil'
  }): Promise<ChatConversation> {
    const res = await apiClient.post<ApiResponse<ChatConversation>>('/chat/conversations', payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Failed to create conversation')
    return res.data.data
  },

  async getConversation(id: number): Promise<ChatConversation> {
    const res = await apiClient.get<ApiResponse<ChatConversation>>(`/chat/conversations/${id}`)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Conversation not found')
    return res.data.data
  },

  async deleteConversation(id: number): Promise<void> {
    await apiClient.delete(`/chat/conversations/${id}`)
  },

  async getHistory(petId?: number | null): Promise<ChatMessage[]> {
    const res = await apiClient.get<ApiResponse<ChatMessage[]>>('/chat/history', {
      params: petId ? { pet_id: petId } : undefined,
    })
    return res.data.data ?? []
  },

  async clearHistory(petId?: number | null): Promise<void> {
    await apiClient.delete('/chat/history', {
      data: petId ? { pet_id: petId } : {},
    })
  },

  async nutrition(payload: { query: string; pet_id?: number | null }): Promise<NutritionResponse> {
    const res = await apiClient.post<ApiResponse<NutritionResponse>>('/nutrition', payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Nutrition guidance failed')
    return res.data.data
  },

  async search(payload: { query: string; max_results?: number }): Promise<SearchResponse> {
    const res = await apiClient.post<ApiResponse<SearchResponse>>('/search', payload)
    if (!res.data.success || !res.data.data) throw new Error(res.data.message || 'Search failed')
    return res.data.data
  },

  streamChat(payload: { message: string; pet_id?: number | null; conversation_id?: number | null }, cb: StreamCallbacks) {
    return executeSse('/chat/stream', payload, cb)
  },

  streamImage(payload: { image: string; prompt?: string; pet_id?: number | null; conversation_id?: number | null }, cb: StreamCallbacks) {
    return executeSse('/chat/image/stream', payload, cb)
  },

  streamVideo(
    payload: {
      storyboard_image: string
      prompt?: string
      pet_id?: number | null
      conversation_id?: number | null
      frame_count?: number
      duration_seconds?: number
      video_size_bytes?: number
    },
    cb: StreamCallbacks,
  ) {
    return executeSse('/chat/video/stream', payload, cb)
  },
}
