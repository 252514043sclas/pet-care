import { useEffect, useState, type ReactNode } from 'react'
import { Bell, LogOut, Menu, Moon, PawPrint, Sun, User, X } from 'lucide-react'
import { NavLink, useLocation, useNavigate } from 'react-router-dom'
import { BrandLogo } from '@/components/BrandLogo'
import { MOBILE_TAB_ITEMS, SIDEBAR_NAV_ITEMS } from '@/routes/navConfig'
import { reminderService } from '@/services/reminderService'
import { useAuth } from '@/store/AuthContext'
import { usePets } from '@/store/PetContext'
import { useTheme } from '@/store/ThemeContext'

interface AppShellProps {
  children: ReactNode
  pageTitle?: string
}

const GROUPS = ['Overview', 'Nutrition & Care', 'Health & Reminders', 'Account'] as const

export function AppShell({ children, pageTitle }: AppShellProps) {
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false)
  const [eligibleCount, setEligibleCount] = useState(0)
  const { user, logout } = useAuth()
  const { pets, activePet, selectPet } = usePets()
  const { theme, toggleTheme } = useTheme()
  const location = useLocation()
  const navigate = useNavigate()

  useEffect(() => {
    if (!user) return
    let active = true
    reminderService
      .getEligibleAll()
      .then((res) => {
        if (!active) return
        const total =
          (Array.isArray(res.vaccinations) ? res.vaccinations.length : 0) +
          (Array.isArray(res.medications) ? res.medications.length : 0) +
          (Array.isArray(res.appointments) ? res.appointments.length : 0)
        setEligibleCount(total)
      })
      .catch(() => undefined)
    return () => {
      active = false
    }
  }, [user, activePet?.id, location.pathname])

  const activeNav = SIDEBAR_NAV_ITEMS.find((item) =>
    item.path === '/' ? location.pathname === '/' : location.pathname.startsWith(item.path),
  )
  const resolvedTitle = pageTitle || activeNav?.label || 'PetCare'

  const handleLogout = async () => {
    await logout()
    navigate('/login', { replace: true })
  }

  const renderSidebarLinks = (onNavigate?: () => void) => (
    <nav className="flex-1 space-y-5 overflow-y-auto px-3 py-4">
      {GROUPS.map((group) => {
        const items = SIDEBAR_NAV_ITEMS.filter((i) => i.group === group)
        return (
          <div key={group} className="space-y-1">
            <p className="px-3 text-[10px] font-bold uppercase tracking-wider text-ink-muted">
              {group}
            </p>
            {items.map((item) => {
              const Icon = item.icon
              return (
                <NavLink
                  key={item.path}
                  to={item.path}
                  end={item.path === '/'}
                  onClick={onNavigate}
                  className={({ isActive }) =>
                    [
                      'flex items-center gap-3 rounded-xl px-3 py-2 text-sm font-medium transition-colors',
                      isActive
                        ? 'bg-mint-soft font-semibold text-emerald-dark'
                        : 'text-ink-secondary hover:bg-soft-bg hover:text-ink-primary',
                    ].join(' ')
                  }
                >
                  <Icon className="h-4 w-4 shrink-0" />
                  <span className="truncate">{item.label}</span>
                </NavLink>
              )
            })}
          </div>
        )
      })}
    </nav>
  )

  return (
    <div className="min-h-screen bg-soft-bg text-ink-primary flex">
      {/* Desktop Sidebar */}
      <aside className="hidden lg:flex lg:w-64 lg:flex-col lg:fixed lg:inset-y-0 border-r border-border-subtle bg-warm-pearl">
        <div className="flex h-16 items-center border-b border-border-subtle px-5">
          <BrandLogo />
        </div>
        {renderSidebarLinks()}
        <div className="border-t border-border-subtle p-3">
          <button
            type="button"
            onClick={handleLogout}
            className="flex w-full items-center gap-3 rounded-xl px-3 py-2 text-sm font-medium text-alert-rose hover:bg-alert-rose-soft transition-colors cursor-pointer"
          >
            <LogOut className="h-4 w-4" />
            <span>Sign Out</span>
          </button>
        </div>
      </aside>

      {/* Tablet / Mobile Slide-over Drawer */}
      {mobileMenuOpen && (
        <div className="fixed inset-0 z-50 flex lg:hidden">
          <div
            className="fixed inset-0 bg-black/45 backdrop-blur-[1px]"
            onClick={() => setMobileMenuOpen(false)}
            aria-hidden="true"
          />
          <aside className="relative z-10 flex w-72 max-w-[82vw] flex-col border-r border-border-subtle bg-warm-pearl shadow-xl">
            <div className="flex h-16 items-center justify-between border-b border-border-subtle px-4">
              <BrandLogo />
              <button
                type="button"
                onClick={() => setMobileMenuOpen(false)}
                aria-label="Close navigation menu"
                className="rounded-lg p-1.5 text-ink-muted hover:bg-soft-bg hover:text-ink-primary cursor-pointer"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            {renderSidebarLinks(() => setMobileMenuOpen(false))}
            <div className="border-t border-border-subtle p-3">
              <button
                type="button"
                onClick={() => {
                  setMobileMenuOpen(false)
                  void handleLogout()
                }}
                className="flex w-full items-center gap-3 rounded-xl px-3 py-2 text-sm font-medium text-alert-rose hover:bg-alert-rose-soft transition-colors cursor-pointer"
              >
                <LogOut className="h-4 w-4" />
                <span>Sign Out</span>
              </button>
            </div>
          </aside>
        </div>
      )}

      {/* Main Content Area */}
      <div className="flex flex-1 flex-col lg:pl-64 min-w-0">
        {/* Top Navbar */}
        <header className="sticky top-0 z-30 flex h-16 items-center justify-between gap-3 border-b border-border-subtle bg-warm-pearl/95 px-4 backdrop-blur-sm sm:px-6">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setMobileMenuOpen(true)}
              aria-label="Open navigation menu"
              className="rounded-xl border border-border-subtle p-2 text-ink-secondary hover:bg-soft-bg lg:hidden cursor-pointer"
            >
              <Menu className="h-5 w-5" />
            </button>
            <h1 className="truncate text-base font-bold text-emerald-dark sm:text-lg">
              {resolvedTitle}
            </h1>
          </div>

          <div className="flex items-center gap-2">
            {/* Active Pet Switcher */}
            {pets.length > 0 ? (
              <div className="hidden sm:inline-flex items-center gap-1.5 rounded-full border border-border-subtle bg-soft-bg px-3 py-1 text-xs font-semibold text-emerald-dark">
                <PawPrint className="h-3.5 w-3.5 text-mint-sage" />
                <select
                  aria-label="Switch active pet"
                  value={activePet?.id ?? ''}
                  onChange={(e) => {
                    const id = Number(e.target.value)
                    if (id) void selectPet(id)
                  }}
                  className="bg-transparent text-xs font-semibold text-emerald-dark focus:outline-none cursor-pointer"
                >
                  {pets.map((p) => (
                    <option key={p.id} value={p.id}>
                      {p.name} ({p.species})
                    </option>
                  ))}
                </select>
              </div>
            ) : (
              <NavLink
                to="/pets/new"
                className="hidden sm:inline-flex items-center gap-1.5 rounded-full border border-dashed border-mint-sage bg-mint-soft px-3 py-1 text-xs font-semibold text-emerald-primary"
              >
                <PawPrint className="h-3.5 w-3.5" />
                <span>Add Pet</span>
              </NavLink>
            )}

            <NavLink
              to="/reminders/vaccinations"
              aria-label="Reminders"
              title={eligibleCount > 0 ? `${eligibleCount} active reminders` : 'Reminders'}
              className="relative rounded-xl border border-border-subtle p-2 text-ink-secondary hover:bg-soft-bg hover:text-emerald-dark transition-colors"
            >
              <Bell className="h-4 w-4" />
              {eligibleCount > 0 && (
                <span className="absolute -right-1 -top-1 flex h-4 min-w-4 items-center justify-center rounded-full bg-alert-rose px-1 text-[10px] font-bold text-white">
                  {eligibleCount > 9 ? '9+' : eligibleCount}
                </span>
              )}
            </NavLink>

            <button
              type="button"
              onClick={() => void toggleTheme()}
              aria-label="Toggle color theme"
              className="rounded-xl border border-border-subtle p-2 text-ink-secondary hover:bg-soft-bg hover:text-emerald-dark transition-colors cursor-pointer"
            >
              {theme === 'dark' ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
            </button>

            <NavLink
              to="/settings"
              title={user ? `${user.name} (${user.email})` : 'Account'}
              className="inline-flex h-9 items-center gap-2 rounded-xl bg-mint-soft px-2.5 text-xs font-semibold text-emerald-primary hover:bg-mint-sage/20 transition-colors"
            >
              <User className="h-4 w-4" />
              <span className="hidden md:inline max-w-24 truncate">{user?.name ?? 'Account'}</span>
            </NavLink>
          </div>
        </header>

        {/* Page Body */}
        <main className="flex-1 px-4 py-6 pb-24 sm:px-6 lg:pb-8">
          <div className="mx-auto max-w-6xl animate-fade-slide-up">{children}</div>
        </main>
      </div>

      {/* Mobile Bottom Navigation */}
      <nav className="fixed inset-x-0 bottom-0 z-30 flex h-16 items-center justify-around border-t border-border-subtle bg-warm-pearl/95 px-2 backdrop-blur-sm md:hidden">
        {MOBILE_TAB_ITEMS.map((tab) => {
          const Icon = tab.icon
          return (
            <NavLink
              key={tab.path}
              to={tab.path}
              end={tab.path === '/'}
              className={({ isActive }) =>
                [
                  'flex flex-col items-center justify-center gap-1 rounded-xl px-2.5 py-1.5 text-[11px] font-semibold transition-colors',
                  isActive ? 'text-emerald-primary' : 'text-ink-muted hover:text-ink-primary',
                ].join(' ')
              }
            >
              <Icon className="h-5 w-5" />
              <span>{tab.label}</span>
            </NavLink>
          )
        })}
      </nav>
    </div>
  )
}
