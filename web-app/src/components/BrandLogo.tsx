import { PawPrint } from 'lucide-react'
import { env } from '@/utils/env'

export function BrandLogo() {
  return (
    <div className="inline-flex items-center gap-2.5">
      <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-emerald-primary text-white shadow-sm">
        <PawPrint className="h-5 w-5" />
      </div>
      <div className="leading-tight">
        <span className="block text-base font-bold tracking-tight text-emerald-dark">
          {env.appName}
        </span>
        <span className="block text-[11px] font-medium text-ink-secondary">
          Web Companion
        </span>
      </div>
    </div>
  )
}
