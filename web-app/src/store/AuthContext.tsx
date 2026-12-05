import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import { getApiErrorMessage, setUnauthorizedHandler } from '@/services/apiClient'
import { authService, type LoginRequest, type RegisterRequest } from '@/services/authService'
import { STORAGE_KEYS } from '@/store/storageKeys'
import type { User } from '@/types/api'

interface AuthContextValue {
  user: User | null
  token: string | null
  isAuthenticated: boolean
  isLoading: boolean
  error: string | null
  clearError: () => void
  login: (payload: LoginRequest) => Promise<void>
  register: (payload: RegisterRequest) => Promise<void>
  logout: () => Promise<void>
  refreshSession: () => Promise<void>
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(() =>
    localStorage.getItem(STORAGE_KEYS.AUTH_TOKEN),
  )
  const [user, setUser] = useState<User | null>(null)
  const [isLoading, setIsLoading] = useState<boolean>(() =>
    Boolean(localStorage.getItem(STORAGE_KEYS.AUTH_TOKEN)),
  )
  const [error, setError] = useState<string | null>(null)

  const clearSessionState = useCallback(() => {
    localStorage.removeItem(STORAGE_KEYS.AUTH_TOKEN)
    localStorage.removeItem(STORAGE_KEYS.ACTIVE_PET_ID)
    setToken(null)
    setUser(null)
  }, [])

  const refreshSession = useCallback(async () => {
    const storedToken = localStorage.getItem(STORAGE_KEYS.AUTH_TOKEN)
    if (!storedToken) {
      setUser(null)
      setIsLoading(false)
      return
    }
    setIsLoading(true)
    try {
      const data = await authService.me()
      setUser(data.user)
      setToken(storedToken)
      setError(null)
    } catch {
      clearSessionState()
    } finally {
      setIsLoading(false)
    }
  }, [clearSessionState])

  useEffect(() => {
    setUnauthorizedHandler(() => {
      clearSessionState()
    })
    return () => setUnauthorizedHandler(null)
  }, [clearSessionState])

  useEffect(() => {
    void refreshSession()
  }, [refreshSession])

  const login = useCallback(async (payload: LoginRequest) => {
    setIsLoading(true)
    setError(null)
    try {
      const data = await authService.login(payload)
      localStorage.setItem(STORAGE_KEYS.AUTH_TOKEN, data.token)
      setToken(data.token)
      setUser(data.user)
    } catch (err) {
      const msg = getApiErrorMessage(err, 'Invalid login credentials')
      setError(msg)
      throw new Error(msg)
    } finally {
      setIsLoading(false)
    }
  }, [])

  const register = useCallback(async (payload: RegisterRequest) => {
    setIsLoading(true)
    setError(null)
    try {
      const data = await authService.register(payload)
      localStorage.setItem(STORAGE_KEYS.AUTH_TOKEN, data.token)
      setToken(data.token)
      setUser(data.user)
    } catch (err) {
      const msg = getApiErrorMessage(err, 'Registration failed')
      setError(msg)
      throw new Error(msg)
    } finally {
      setIsLoading(false)
    }
  }, [])

  const logout = useCallback(async () => {
    try {
      if (localStorage.getItem(STORAGE_KEYS.AUTH_TOKEN)) {
        await authService.logout()
      }
    } catch {
      // Clear local session even if server token already expired
    } finally {
      clearSessionState()
      setError(null)
    }
  }, [clearSessionState])

  const clearError = useCallback(() => setError(null), [])

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        isAuthenticated: Boolean(token && user),
        isLoading,
        error,
        clearError,
        login,
        register,
        logout,
        refreshSession,
      }}
    >
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext)
  if (!ctx) {
    throw new Error('useAuth must be used within an AuthProvider')
  }
  return ctx
}
