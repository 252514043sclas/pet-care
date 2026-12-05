import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import { preferenceService } from '@/services/preferenceService'
import { useAuth } from '@/store/AuthContext'
import { STORAGE_KEYS } from '@/store/storageKeys'
import type { FontSize, ThemeMode } from '@/types/api'

interface ThemeContextValue {
  theme: ThemeMode
  fontSize: FontSize
  isSyncing: boolean
  setTheme: (mode: ThemeMode) => Promise<void>
  toggleTheme: () => Promise<void>
  setFontSize: (size: FontSize) => Promise<void>
}

const ThemeContext = createContext<ThemeContextValue | null>(null)

export function ThemeProvider({ children }: { children: ReactNode }) {
  const { isAuthenticated } = useAuth()
  const [theme, setThemeState] = useState<ThemeMode>(() => {
    const saved = localStorage.getItem(STORAGE_KEYS.THEME_MODE)
    return saved === 'dark' || saved === 'light' || saved === 'system' ? saved : 'light'
  })
  const [fontSize, setFontSizeState] = useState<FontSize>(() => {
    const saved = localStorage.getItem(STORAGE_KEYS.FONT_SIZE)
    return saved === 'small' || saved === 'normal' || saved === 'large' ? saved : 'normal'
  })
  const [isSyncing, setIsSyncing] = useState(false)

  useEffect(() => {
    const root = document.documentElement
    const media = window.matchMedia('(prefers-color-scheme: dark)')

    const applyTheme = () => {
      const isDark = theme === 'dark' || (theme === 'system' && media.matches)
      root.classList.toggle('dark', isDark)
    }

    applyTheme()
    localStorage.setItem(STORAGE_KEYS.THEME_MODE, theme)

    if (theme === 'system') {
      media.addEventListener('change', applyTheme)
      return () => media.removeEventListener('change', applyTheme)
    }
    return undefined
  }, [theme])

  useEffect(() => {
    document.documentElement.setAttribute('data-font-size', fontSize)
    localStorage.setItem(STORAGE_KEYS.FONT_SIZE, fontSize)
  }, [fontSize])

  useEffect(() => {
    if (!isAuthenticated) return
    let active = true
    preferenceService
      .get()
      .then((prefs) => {
        if (!active) return
        if (prefs.theme_mode === 'system' || prefs.theme_mode === 'light' || prefs.theme_mode === 'dark') {
          setThemeState(prefs.theme_mode)
        }
        if (prefs.font_size === 'small' || prefs.font_size === 'normal' || prefs.font_size === 'large') {
          setFontSizeState(prefs.font_size)
        }
      })
      .catch(() => {
        // Keep local preference if offline
      })
    return () => {
      active = false
    }
  }, [isAuthenticated])

  const setTheme = useCallback(
    async (mode: ThemeMode) => {
      setThemeState(mode)
      if (!isAuthenticated) return
      setIsSyncing(true)
      try {
        await preferenceService.update({ theme_mode: mode })
      } finally {
        setIsSyncing(false)
      }
    },
    [isAuthenticated],
  )

  const toggleTheme = useCallback(async () => {
    const next: ThemeMode = theme === 'dark' ? 'light' : 'dark'
    await setTheme(next)
  }, [theme, setTheme])

  const setFontSize = useCallback(
    async (size: FontSize) => {
      setFontSizeState(size)
      if (!isAuthenticated) return
      setIsSyncing(true)
      try {
        await preferenceService.update({ font_size: size })
      } finally {
        setIsSyncing(false)
      }
    },
    [isAuthenticated],
  )

  return (
    <ThemeContext.Provider
      value={{
        theme,
        fontSize,
        isSyncing,
        setTheme,
        toggleTheme,
        setFontSize,
      }}
    >
      {children}
    </ThemeContext.Provider>
  )
}

export function useTheme(): ThemeContextValue {
  const ctx = useContext(ThemeContext)
  if (!ctx) {
    throw new Error('useTheme must be used within a ThemeProvider')
  }
  return ctx
}
