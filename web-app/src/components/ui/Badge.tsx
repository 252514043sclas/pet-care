import type { HTMLAttributes } from 'react'

type BadgeVariant = 'emerald' | 'mint' | 'amber' | 'rose' | 'sky' | 'neutral'

export interface BadgeProps extends HTMLAttributes<HTMLSpanElement> {
  variant?: BadgeVariant
}

const BADGE_CLASSES: Record<BadgeVariant, string> = {
  emerald: 'bg-mint-soft text-emerald-primary border-emerald-primary/15',
  mint: 'bg-mint-soft text-mint-sage border-mint-sage/20',
  amber: 'bg-amber-soft text-amber-700 border-amber-accent/25',
  rose: 'bg-alert-rose-soft text-alert-rose border-alert-rose/20',
  sky: 'bg-sky-soft text-sky-blue border-sky-blue/20',
  neutral: 'bg-soft-bg text-ink-secondary border-border-subtle',
}

export function Badge({ variant = 'emerald', className = '', children, ...props }: BadgeProps) {
  return (
    <span
      className={[
        'inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-[11px] font-semibold',
        BADGE_CLASSES[variant],
        className,
      ].join(' ')}
      {...props}
    >
      {children}
    </span>
  )
}
