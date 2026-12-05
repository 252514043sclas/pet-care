import { useState, type FormEvent } from 'react'
import { CheckCircle2, Eye, EyeOff, Lock, Mail } from 'lucide-react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { Button, Dialog, Input, useToast } from '@/components/ui'
import { AuthLayout } from '@/layouts/AuthLayout'
import { authService, getApiErrorMessage } from '@/services'
import { useAuth } from '@/store/AuthContext'

export function LoginPage() {
  const { login, isAuthenticated, isLoading, error, clearError } = useAuth()
  const { showToast } = useToast()
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: { pathname?: string } } | null)?.from?.pathname || '/'

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [localError, setLocalError] = useState<string | null>(null)

  const [forgotOpen, setForgotOpen] = useState(false)
  const [resetEmail, setResetEmail] = useState('')
  const [resetLoading, setResetLoading] = useState(false)
  const [resetError, setResetError] = useState<string | null>(null)
  const [resetSuccess, setResetSuccess] = useState<string | null>(null)

  if (isAuthenticated) {
    return <Navigate to={from} replace />
  }

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    clearError()
    setLocalError(null)
    if (!email.trim()) {
      setLocalError('Please enter your email or user ID.')
      return
    }
    if (!password) {
      setLocalError('Please enter your password.')
      return
    }
    try {
      await login({ email: email.trim(), password })
      showToast({ title: 'Welcome back', description: 'Signed in successfully.', variant: 'success' })
      navigate(from, { replace: true })
    } catch {
      // Error surfaced via AuthContext
    }
  }

  const handleForgotPassword = async () => {
    setResetError(null)
    const trimmed = resetEmail.trim()
    if (!trimmed || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(trimmed)) {
      setResetError('Please enter a valid email address.')
      return
    }
    setResetLoading(true)
    try {
      const msg = await authService.forgotPassword(trimmed)
      setResetSuccess(msg)
      setForgotOpen(false)
      setResetEmail('')
    } catch (err) {
      setResetError(getApiErrorMessage(err, 'Unable to send reset request'))
    } finally {
      setResetLoading(false)
    }
  }

  const displayError = localError || error

  return (
    <AuthLayout title="Sign In" subtitle="Access your pet profiles, schedules & AI assistant">
      <form onSubmit={handleSubmit} className="space-y-4">
        {resetSuccess && (
          <div className="flex items-start gap-2 rounded-xl border border-mint-sage/35 bg-mint-soft px-3.5 py-2.5 text-xs font-medium text-emerald-dark">
            <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-mint-sage" />
            <span>{resetSuccess}</span>
          </div>
        )}

        {displayError && (
          <div className="rounded-xl border border-alert-rose/30 bg-alert-rose-soft px-3.5 py-2.5 text-xs font-medium text-alert-rose">
            {displayError}
          </div>
        )}

        <Input
          label="Email or User ID"
          type="text"
          name="email"
          placeholder="you@example.com"
          value={email}
          onChange={(e) => setEmail(e.target.value)}
          leftIcon={<Mail className="h-4 w-4" />}
          required
          requiredMark
        />

        <Input
          label="Password"
          type={showPassword ? 'text' : 'password'}
          name="password"
          placeholder="Enter your password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          leftIcon={<Lock className="h-4 w-4" />}
          rightElement={
            <button
              type="button"
              onClick={() => setShowPassword((prev) => !prev)}
              aria-label={showPassword ? 'Hide password' : 'Show password'}
              className="text-ink-muted hover:text-ink-primary cursor-pointer"
            >
              {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
            </button>
          }
          required
          requiredMark
        />

        <div className="flex justify-end">
          <button
            type="button"
            onClick={() => {
              setResetError(null)
              setForgotOpen(true)
            }}
            className="text-xs font-semibold text-emerald-primary hover:underline cursor-pointer"
          >
            Forgot Password?
          </button>
        </div>

        <Button type="submit" fullWidth loading={isLoading} size="lg">
          Sign In
        </Button>

        <p className="text-center text-xs text-ink-secondary">
          Don&apos;t have an account?{' '}
          <Link to="/signup" className="font-semibold text-emerald-primary hover:underline">
            Create one
          </Link>
        </p>
      </form>

      <Dialog
        open={forgotOpen}
        onClose={() => setForgotOpen(false)}
        title="Reset Password"
        description="Enter your registered email address to request a password reset link."
        footer={
          <>
            <Button variant="outline" size="sm" onClick={() => setForgotOpen(false)}>
              Cancel
            </Button>
            <Button size="sm" loading={resetLoading} onClick={() => void handleForgotPassword()}>
              Send Reset Link
            </Button>
          </>
        }
      >
        <div className="space-y-3">
          {resetError && (
            <p className="rounded-lg bg-alert-rose-soft px-3 py-2 text-xs font-medium text-alert-rose">
              {resetError}
            </p>
          )}
          <Input
            label="Registered Email"
            type="email"
            placeholder="you@example.com"
            value={resetEmail}
            onChange={(e) => setResetEmail(e.target.value)}
            leftIcon={<Mail className="h-4 w-4" />}
          />
        </div>
      </Dialog>
    </AuthLayout>
  )
}
