import { useState } from 'react'
import { ArrowRight, Bot, HeartPulse, ShieldCheck } from 'lucide-react'
import { Link, Navigate } from 'react-router-dom'
import { BrandLogo } from '@/components/BrandLogo'
import { Button } from '@/components/ui'
import { useAuth } from '@/store/AuthContext'

const SLIDES = [
  {
    title: 'Personalized Pet Health',
    description:
      'Track vaccinations, medications, veterinary appointments, and dynamic wellness scores for every pet in your home.',
    icon: HeartPulse,
  },
  {
    title: 'Smart Diet & Food Safety',
    description:
      'Log daily meals, monitor calorie targets, track weight trends, and check safe vs. toxic foods instantly.',
    icon: ShieldCheck,
  },
  {
    title: 'Multimodal AI Pet Care',
    description:
      'Ask questions in English, Tamil, or Tanglish and analyze pet photos or videos with our local Qwen3-VL assistant.',
    icon: Bot,
  },
]

export function WelcomePage() {
  const { isAuthenticated } = useAuth()
  const [page, setPage] = useState(0)

  if (isAuthenticated) {
    return <Navigate to="/" replace />
  }

  const current = SLIDES[page]
  const Icon = current.icon

  return (
    <div className="min-h-screen bg-soft-bg px-4 py-8 flex flex-col items-center justify-center">
      <div className="w-full max-w-lg rounded-2xl border border-border-subtle bg-warm-pearl p-6 sm:p-8 shadow-sm space-y-6">
        <div className="flex items-center justify-between">
          <BrandLogo />
          <Link to="/login" className="text-xs font-semibold text-ink-secondary hover:text-emerald-primary">
            Skip
          </Link>
        </div>

        <div className="flex flex-col items-center text-center py-4 space-y-4">
          <div className="flex h-16 w-16 items-center justify-center rounded-2xl bg-mint-soft text-emerald-primary">
            <Icon className="h-8 w-8" />
          </div>
          <h1 className="text-xl font-bold text-emerald-dark">{current.title}</h1>
          <p className="text-sm text-ink-secondary leading-relaxed max-w-md">{current.description}</p>
        </div>

        <div className="flex justify-center gap-2">
          {SLIDES.map((s, idx) => (
            <button
              key={s.title}
              type="button"
              onClick={() => setPage(idx)}
              aria-label={`Slide ${idx + 1}`}
              className={[
                'h-2 rounded-full transition-all cursor-pointer',
                idx === page ? 'w-6 bg-emerald-primary' : 'w-2 bg-border-subtle',
              ].join(' ')}
            />
          ))}
        </div>

        <div className="flex flex-col gap-2.5 sm:flex-row">
          {page < SLIDES.length - 1 ? (
            <Button
              fullWidth
              size="lg"
              onClick={() => setPage((p) => p + 1)}
              rightIcon={<ArrowRight className="h-4 w-4" />}
            >
              Continue
            </Button>
          ) : (
            <>
              <Link to="/signup" className="flex-1">
                <Button fullWidth size="lg">
                  Get Started
                </Button>
              </Link>
              <Link to="/login" className="flex-1">
                <Button fullWidth size="lg" variant="outline">
                  Sign In
                </Button>
              </Link>
            </>
          )}
        </div>
      </div>
    </div>
  )
}
