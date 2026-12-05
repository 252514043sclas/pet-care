import { ToastProvider } from '@/components/ui'
import { AppRouter } from '@/routes/AppRouter'
import { AuthProvider } from '@/store/AuthContext'
import { PetProvider } from '@/store/PetContext'
import { ThemeProvider } from '@/store/ThemeContext'

export function App() {
  return (
    <AuthProvider>
      <PetProvider>
        <ThemeProvider>
          <ToastProvider>
            <AppRouter />
          </ToastProvider>
        </ThemeProvider>
      </PetProvider>
    </AuthProvider>
  )
}

export default App
