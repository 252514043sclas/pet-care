import type { InputHTMLAttributes, ReactNode, SelectHTMLAttributes, TextareaHTMLAttributes } from 'react'

interface BaseFieldProps {
  label?: string
  helperText?: string
  error?: string
  requiredMark?: boolean
}

export interface InputProps extends BaseFieldProps, InputHTMLAttributes<HTMLInputElement> {
  leftIcon?: ReactNode
  rightElement?: ReactNode
}

export function Input({
  label,
  helperText,
  error,
  requiredMark,
  leftIcon,
  rightElement,
  id,
  className = '',
  ...props
}: InputProps) {
  const fieldId = id || props.name

  return (
    <div className="space-y-1.5">
      {label && (
        <label htmlFor={fieldId} className="block text-xs font-semibold text-ink-secondary">
          {label}
          {requiredMark && <span className="ml-0.5 text-alert-rose">*</span>}
        </label>
      )}
      <div className="relative flex items-center">
        {leftIcon && (
          <span className="pointer-events-none absolute left-3 text-ink-muted">{leftIcon}</span>
        )}
        <input
          id={fieldId}
          className={[
            'h-10 w-full rounded-xl border bg-warm-pearl px-3 text-sm text-ink-primary transition-colors',
            'placeholder:text-ink-muted focus:outline-none focus:ring-2',
            leftIcon ? 'pl-9' : '',
            rightElement ? 'pr-10' : '',
            error
              ? 'border-alert-rose focus:border-alert-rose focus:ring-alert-rose/20'
              : 'border-border-subtle focus:border-mint-sage focus:ring-mint-sage/20',
            className,
          ].join(' ')}
          {...props}
        />
        {rightElement && <span className="absolute right-2.5 flex items-center">{rightElement}</span>}
      </div>
      {error ? (
        <p className="text-xs font-medium text-alert-rose">{error}</p>
      ) : helperText ? (
        <p className="text-xs text-ink-muted">{helperText}</p>
      ) : null}
    </div>
  )
}

export interface TextAreaProps extends BaseFieldProps, TextareaHTMLAttributes<HTMLTextAreaElement> {}

export function TextArea({
  label,
  helperText,
  error,
  requiredMark,
  id,
  className = '',
  rows = 3,
  ...props
}: TextAreaProps) {
  const fieldId = id || props.name

  return (
    <div className="space-y-1.5">
      {label && (
        <label htmlFor={fieldId} className="block text-xs font-semibold text-ink-secondary">
          {label}
          {requiredMark && <span className="ml-0.5 text-alert-rose">*</span>}
        </label>
      )}
      <textarea
        id={fieldId}
        rows={rows}
        className={[
          'w-full rounded-xl border bg-warm-pearl p-3 text-sm text-ink-primary transition-colors',
          'placeholder:text-ink-muted focus:outline-none focus:ring-2',
          error
            ? 'border-alert-rose focus:border-alert-rose focus:ring-alert-rose/20'
            : 'border-border-subtle focus:border-mint-sage focus:ring-mint-sage/20',
          className,
        ].join(' ')}
        {...props}
      />
      {error ? (
        <p className="text-xs font-medium text-alert-rose">{error}</p>
      ) : helperText ? (
        <p className="text-xs text-ink-muted">{helperText}</p>
      ) : null}
    </div>
  )
}

export interface SelectOption {
  value: string
  label: string
}

export interface SelectProps extends BaseFieldProps, SelectHTMLAttributes<HTMLSelectElement> {
  options: SelectOption[]
}

export function Select({
  label,
  helperText,
  error,
  requiredMark,
  options,
  id,
  className = '',
  ...props
}: SelectProps) {
  const fieldId = id || props.name

  return (
    <div className="space-y-1.5">
      {label && (
        <label htmlFor={fieldId} className="block text-xs font-semibold text-ink-secondary">
          {label}
          {requiredMark && <span className="ml-0.5 text-alert-rose">*</span>}
        </label>
      )}
      <select
        id={fieldId}
        className={[
          'h-10 w-full rounded-xl border bg-warm-pearl px-3 text-sm text-ink-primary transition-colors',
          'focus:outline-none focus:ring-2',
          error
            ? 'border-alert-rose focus:border-alert-rose focus:ring-alert-rose/20'
            : 'border-border-subtle focus:border-mint-sage focus:ring-mint-sage/20',
          className,
        ].join(' ')}
        {...props}
      >
        {options.map((opt) => (
          <option key={opt.value} value={opt.value}>
            {opt.label}
          </option>
        ))}
      </select>
      {error ? (
        <p className="text-xs font-medium text-alert-rose">{error}</p>
      ) : helperText ? (
        <p className="text-xs text-ink-muted">{helperText}</p>
      ) : null}
    </div>
  )
}
