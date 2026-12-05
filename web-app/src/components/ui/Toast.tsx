import { createContext, useCallback, useContext, useState, type ReactNode } from 'react'
import { AlertTriangle, CheckCircle2, Info, X, XCircle } from 'lucide-react'

type ToastVariant = 'success' | 'error' | 'warning' | 'info'

interface ToastItem {
  id: number
  title: string
  description?: string
  variant: ToastVariant
}

interface ToastContextValue {
  showToast: (toast: Omit<ToastItem, 'id'>) => void
}

const ToastContext = createContext<ToastContextValue | null>(null)

const VARIANT_STYLES: Record<ToastVariant, { border: string; icon: ReactNode }> = {
  success: {
    border: 'border-mint-sage/40',
    icon: <CheckCircle2 className="h-4 w-4 text-mint-sage" />,
  },
  error: {
    border: 'border-alert-rose/40',
    icon: <XCircle className="h-4 w-4 text-alert-rose" />,
  },
  warning: {
    border: 'border-amber-accent/40',
    icon: <AlertTriangle className="h-4 w-4 text-amber-accent" />,
  },
  info: {
    border: 'border-sky-blue/40',
    icon: <Info className="h-4 w-4 text-sky-blue" />,
  },
}

export function ToastProvider({ children }: { children: ReactNode }) {
  const [toasts, setToasts] = useState<ToastItem[]>([])

  const dismiss = useCallback((id: number) => {
    setToasts((prev) => prev.filter((t) => t.id !== id))
  }, [])

  const showToast = useCallback(
    (toast: Omit<ToastItem, 'id'>) => {
      const id = Date.now() + Math.floor(Math.random() * 1000)
      setToasts((prev) => [...prev, { ...toast, id }])
      window.setTimeout(() => dismiss(id), 4000)
    },
    [dismiss],
  )

  return (
    <ToastContext.Provider value={{ showToast }}>
      {children}
      <div className="fixed right-4 bottom-20 z-50 flex w-full max-w-sm flex-col gap-2 md:bottom-4">
        {toasts.map((t) => {
          const style = VARIANT_STYLES[t.variant]
          return (
            <div
              key={t.id}
              className={`animate-fade-slide-up flex items-start gap-2.5 rounded-xl border bg-warm-pearl p-3.5 shadow-lg ${style.border}`}
            >
              <span className="mt-0.5 shrink-0">{style.icon}</span>
              <div className="flex-1 text-xs">
                <p className="font-semibold text-ink-primary">{t.title}</p>
                {t.description && <p className="mt-0.5 text-ink-secondary">{t.description}</p>}
              </div>
              <button
                type="button"
                onClick={() => dismiss(t.id)}
                aria-label="Dismiss notification"
                className="rounded p-0.5 text-ink-muted hover:text-ink-primary cursor-pointer"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            </div>
          )
        })}
      </div>
    </ToastContext.Provider>
  )
}

export function useToast(): ToastContextValue {
  const ctx = useContext(ToastContext)
  if (!ctx) {
    throw new Error('useToast must be used within a ToastProvider')
  }
  return ctx
}
