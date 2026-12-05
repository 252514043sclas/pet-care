import type { ReactNode } from 'react'
import { BrandLogo } from '@/components/BrandLogo'

interface AuthLayoutProps {
  title: string
  subtitle?: string
  children: ReactNode
}

export function AuthLayout({ title, subtitle, children }: AuthLayoutProps) {
  return (
    <div className="min-h-screen bg-soft-bg px-4 py-8 flex flex-col items-center justify-center">
      <div className="w-full max-w-md space-y-6">
        <div className="flex justify-center">
          <BrandLogo />
        </div>
        <div className="rounded-2xl border border-border-subtle bg-warm-pearl p-6 sm:p-8 shadow-sm">
          <div className="mb-6 text-center">
            <h1 className="text-xl font-bold text-emerald-dark">{title}</h1>
            {subtitle && <p className="mt-1 text-xs text-ink-secondary">{subtitle}</p>}
          </div>
          {children}
        </div>
      </div>
    </div>
  )
}
