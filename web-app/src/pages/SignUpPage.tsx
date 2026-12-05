import { useState, type FormEvent } from 'react'
import { Eye, EyeOff, Lock, Mail, User } from 'lucide-react'
import { Link, Navigate, useNavigate } from 'react-router-dom'
import { Button, Input, useToast } from '@/components/ui'
import { AuthLayout } from '@/layouts/AuthLayout'
import { useAuth } from '@/store/AuthContext'

export function SignUpPage() {
  const { register, isAuthenticated, isLoading, error, clearError } = useAuth()
  const { showToast } = useToast()
  const navigate = useNavigate()

  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [localError, setLocalError] = useState<string | null>(null)

  if (isAuthenticated) {
    return <Navigate to="/" replace />
  }

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    clearError()
    setLocalError(null)
    if (name.trim().length < 2) {
      setLocalError('Name must be at least 2 characters.')
      return
    }
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      setLocalError('Please enter a valid email address.')
      return
    }
    if (password.length < 6) {
      setLocalError('Password must be at least 6 characters.')
      return
    }
    if (password !== confirmPassword) {
      setLocalError('Passwords do not match.')
      return
    }
    try {
      await register({ name: name.trim(), email: email.trim(), password })
      showToast({ title: 'Account created', description: 'Welcome to PetCare!', variant: 'success' })
      navigate('/', { replace: true })
    } catch {
      // Error surfaced via AuthContext
    }
  }

  const activeError = localError || error

  return (
    <AuthLayout title="Create Account" subtitle="Start tracking your pet's health & nutrition">
      <form onSubmit={handleSubmit} className="space-y-4">
        {activeError && (
          <div className="rounded-xl border border-alert-rose/30 bg-alert-rose-soft px-3.5 py-2.5 text-xs font-medium text-alert-rose">
            {activeError}
          </div>
        )}

        <Input
          label="Full Name"
          type="text"
          name="name"
          placeholder="Kavya"
          value={name}
          onChange={(e) => setName(e.target.value)}
          leftIcon={<User className="h-4 w-4" />}
          required
          requiredMark
        />

        <Input
          label="Email Address"
          type="email"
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
          placeholder="Minimum 6 characters"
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

        <Input
          label="Confirm Password"
          type={showPassword ? 'text' : 'password'}
          name="confirmPassword"
          placeholder="Re-enter your password"
          value={confirmPassword}
          onChange={(e) => setConfirmPassword(e.target.value)}
          leftIcon={<Lock className="h-4 w-4" />}
          required
          requiredMark
        />

        <Button type="submit" fullWidth loading={isLoading} size="lg">
          Create Account
        </Button>

        <p className="text-center text-xs text-ink-secondary">
          Already have an account?{' '}
          <Link to="/login" className="font-semibold text-emerald-primary hover:underline">
            Sign In
          </Link>
        </p>
      </form>
    </AuthLayout>
  )
}
