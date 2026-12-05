import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { CardSkeleton } from '@/components/ui'
import { useAuth } from '@/store/AuthContext'

export function ProtectedRoute({ children }: { children: ReactNode }) {
  const { isAuthenticated, isLoading } = useAuth()
  const location = useLocation()

  if (isLoading) {
    return (
      <div className="min-h-screen bg-soft-bg p-6">
        <div className="mx-auto max-w-4xl space-y-4">
          <CardSkeleton />
          <CardSkeleton />
        </div>
      </div>
    )
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />
  }

  return <>{children}</>
}
