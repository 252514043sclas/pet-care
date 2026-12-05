import { lazy, Suspense } from 'react'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { CardSkeleton } from '@/components/ui'
import { ProtectedRoute } from '@/routes/ProtectedRoute'

const WelcomePage = lazy(() => import('@/pages/WelcomePage').then((m) => ({ default: m.WelcomePage })))
const LoginPage = lazy(() => import('@/pages/LoginPage').then((m) => ({ default: m.LoginPage })))
const SignUpPage = lazy(() => import('@/pages/SignUpPage').then((m) => ({ default: m.SignUpPage })))
const AddPetPage = lazy(() => import('@/pages/AddPetPage').then((m) => ({ default: m.AddPetPage })))
const HomePage = lazy(() => import('@/pages/HomePage').then((m) => ({ default: m.HomePage })))
const AIChatPage = lazy(() => import('@/pages/AIChatPage').then((m) => ({ default: m.AIChatPage })))
const PetProfilePage = lazy(() => import('@/pages/PetProfilePage').then((m) => ({ default: m.PetProfilePage })))
const DietPage = lazy(() => import('@/pages/DietPage').then((m) => ({ default: m.DietPage })))
const SafeFoodsPage = lazy(() => import('@/pages/SafeFoodsPage').then((m) => ({ default: m.SafeFoodsPage })))
const WeightTrackerPage = lazy(() =>
  import('@/pages/WeightTrackerPage').then((m) => ({ default: m.WeightTrackerPage })),
)
const GroomingCarePage = lazy(() =>
  import('@/pages/GroomingCarePage').then((m) => ({ default: m.GroomingCarePage })),
)
const HealthPage = lazy(() => import('@/pages/HealthPage').then((m) => ({ default: m.HealthPage })))
const VaccinationsPage = lazy(() =>
  import('@/pages/VaccinationsPage').then((m) => ({ default: m.VaccinationsPage })),
)
const MedicationsPage = lazy(() =>
  import('@/pages/MedicationsPage').then((m) => ({ default: m.MedicationsPage })),
)
const AppointmentsPage = lazy(() =>
  import('@/pages/AppointmentsPage').then((m) => ({ default: m.AppointmentsPage })),
)
const SettingsPage = lazy(() => import('@/pages/SettingsPage').then((m) => ({ default: m.SettingsPage })))

function RouteFallback() {
  return (
    <div className="mx-auto max-w-6xl space-y-4 p-6">
      <CardSkeleton />
      <CardSkeleton />
    </div>
  )
}

export function AppRouter() {
  return (
    <BrowserRouter>
      <Suspense fallback={<RouteFallback />}>
        <Routes>
          {/* Public / Auth Routes */}
          <Route path="/welcome" element={<WelcomePage />} />
          <Route path="/login" element={<LoginPage />} />
          <Route path="/signup" element={<SignUpPage />} />

          {/* Protected Application Routes */}
          <Route
            path="/pets/new"
            element={
              <ProtectedRoute>
                <AddPetPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/"
            element={
              <ProtectedRoute>
                <HomePage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/ai-chat"
            element={
              <ProtectedRoute>
                <AIChatPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/profile"
            element={
              <ProtectedRoute>
                <PetProfilePage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/diet"
            element={
              <ProtectedRoute>
                <DietPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/diet/foods"
            element={
              <ProtectedRoute>
                <SafeFoodsPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/diet/weight"
            element={
              <ProtectedRoute>
                <WeightTrackerPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/care"
            element={
              <ProtectedRoute>
                <GroomingCarePage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/health"
            element={
              <ProtectedRoute>
                <HealthPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/reminders/vaccinations"
            element={
              <ProtectedRoute>
                <VaccinationsPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/reminders/medications"
            element={
              <ProtectedRoute>
                <MedicationsPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/reminders/appointments"
            element={
              <ProtectedRoute>
                <AppointmentsPage />
              </ProtectedRoute>
            }
          />
          <Route
            path="/settings"
            element={
              <ProtectedRoute>
                <SettingsPage />
              </ProtectedRoute>
            }
          />

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </Suspense>
    </BrowserRouter>
  )
}
