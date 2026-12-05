import type { HTMLAttributes, ReactNode } from 'react'

export function Card({ className = '', children, ...props }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div
      className={[
        'rounded-2xl border border-border-subtle bg-warm-pearl shadow-xs transition-colors',
        className,
      ].join(' ')}
      {...props}
    >
      {children}
    </div>
  )
}

export function CardHeader({ className = '', children, ...props }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div className={['flex items-start justify-between gap-3 px-5 pt-5', className].join(' ')} {...props}>
      {children}
    </div>
  )
}

export function CardTitle({ className = '', children, ...props }: HTMLAttributes<HTMLHeadingElement>) {
  return (
    <h3 className={['text-base font-bold text-emerald-dark', className].join(' ')} {...props}>
      {children}
    </h3>
  )
}

export function CardDescription({ className = '', children, ...props }: HTMLAttributes<HTMLParagraphElement>) {
  return (
    <p className={['mt-0.5 text-xs text-ink-secondary', className].join(' ')} {...props}>
      {children}
    </p>
  )
}

export function CardContent({ className = '', children, ...props }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div className={['p-5', className].join(' ')} {...props}>
      {children}
    </div>
  )
}

export interface StatCardProps {
  label: string
  value: string | number
  hint?: string
  icon?: ReactNode
  accent?: 'emerald' | 'mint' | 'amber' | 'rose' | 'sky'
}

const ACCENT_BG: Record<NonNullable<StatCardProps['accent']>, string> = {
  emerald: 'bg-mint-soft text-emerald-primary',
  mint: 'bg-mint-soft text-mint-sage',
  amber: 'bg-amber-soft text-amber-accent',
  rose: 'bg-alert-rose-soft text-alert-rose',
  sky: 'bg-sky-soft text-sky-blue',
}

export function StatCard({ label, value, hint, icon, accent = 'emerald' }: StatCardProps) {
  return (
    <Card className="p-4 sm:p-5">
      <div className="flex items-start justify-between gap-3">
        <div>
          <p className="text-xs font-semibold uppercase tracking-wide text-ink-muted">{label}</p>
          <p className="mt-1.5 text-2xl font-bold tracking-tight text-emerald-dark">{value}</p>
          {hint && <p className="mt-1 text-xs text-ink-secondary">{hint}</p>}
        </div>
        {icon && (
          <div className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-xl ${ACCENT_BG[accent]}`}>
            {icon}
          </div>
        )}
      </div>
    </Card>
  )
}
