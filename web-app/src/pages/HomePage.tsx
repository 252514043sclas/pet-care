import {
  Activity,
  AlertCircle,
  ArrowRight,
  Bot,
  CalendarClock,
  CheckCircle2,
  Circle,
  HeartPulse,
  PawPrint,
  Pill,
  Plus,
  RefreshCw,
  Scissors,
  Settings,
  ShieldCheck,
  Syringe,
  Utensils,
} from 'lucide-react'
import { Link } from 'react-router-dom'
import {
  Badge,
  Button,
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
  CardSkeleton,
  StatCard,
  useToast,
} from '@/components/ui'
import { useDashboardData } from '@/hooks/useDashboardData'
import { AppShell } from '@/layouts/AppShell'
import { dietService, groomingService } from '@/services'
import { useAuth } from '@/store/AuthContext'
import { usePets } from '@/store/PetContext'
import { resolveAssetUrl } from '@/utils/media'

export function HomePage() {
  const { user } = useAuth()
  const { activePet, pets } = usePets()
  const { data, isLoading, error, refresh } = useDashboardData()
  const { showToast } = useToast()

  const handleToggleCare = async (id: number) => {
    try {
      await groomingService.toggleCareReminder(id)
      await refresh()
      showToast({ title: 'Reminder updated', variant: 'success' })
    } catch {
      showToast({ title: 'Could not update reminder', variant: 'error' })
    }
  }

  const handleToggleSchedule = async (id: number) => {
    try {
      await dietService.toggleScheduleReminder(id)
      await refresh()
      showToast({ title: 'Schedule alert updated', variant: 'success' })
    } catch {
      showToast({ title: 'Could not update feeding alert', variant: 'error' })
    }
  }

  const petAvatar = resolveAssetUrl(activePet?.image_url)
  const weightHistory = data.weightOverview?.history ?? []
  const latestWeight = weightHistory[0]
  const prevWeight = weightHistory[1]
  const weightDelta =
    latestWeight && prevWeight
      ? Number((Number(latestWeight.weight_kg) - Number(prevWeight.weight_kg)).toFixed(2))
      : null

  const quickModules = [
    { label: 'AI Pet Assistant', to: '/ai-chat', icon: Bot, color: 'bg-mint-soft text-emerald-primary' },
    { label: 'Diet & Meals', to: '/diet', icon: Utensils, color: 'bg-amber-soft text-amber-accent' },
    { label: 'Safe vs Toxic Foods', to: '/diet/foods', icon: ShieldCheck, color: 'bg-mint-soft text-mint-sage' },
    { label: 'Weight Tracker', to: '/diet/weight', icon: Activity, color: 'bg-sky-soft text-sky-blue' },
    { label: 'Grooming & Care', to: '/care', icon: Scissors, color: 'bg-lavender-soft text-lavender-accent' },
    { label: 'Vaccinations', to: '/reminders/vaccinations', icon: Syringe, color: 'bg-mint-soft text-emerald-primary' },
    { label: 'Medications', to: '/reminders/medications', icon: Pill, color: 'bg-alert-rose-soft text-alert-rose' },
    { label: 'Appointments', to: '/reminders/appointments', icon: CalendarClock, color: 'bg-sky-soft text-sky-blue' },
    { label: 'Health & Reports', to: '/health', icon: HeartPulse, color: 'bg-mint-soft text-emerald-primary' },
    { label: 'Settings', to: '/settings', icon: Settings, color: 'bg-soft-bg text-ink-secondary' },
  ]

  return (
    <AppShell pageTitle="Dashboard">
      <div className="space-y-6">
        {/* Welcome Banner & Active Pet Profile */}
        <Card className="p-5 sm:p-6">
          <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-center gap-4">
              <div className="flex h-14 w-14 shrink-0 items-center justify-center overflow-hidden rounded-2xl border border-border-subtle bg-mint-soft text-emerald-primary">
                {petAvatar ? (
                  <img
                    src={petAvatar}
                    alt={activePet?.name ?? 'Pet'}
                    className="h-full w-full object-cover"
                    loading="lazy"
                  />
                ) : (
                  <PawPrint className="h-7 w-7" />
                )}
              </div>
              <div>
                <p className="text-xs font-semibold uppercase tracking-wide text-mint-sage">
                  Welcome back, {user?.name ?? 'Pet Parent'}
                </p>
                {activePet ? (
                  <>
                    <h2 className="text-xl font-bold text-emerald-dark">{activePet.name}</h2>
                    <p className="text-xs text-ink-secondary">
                      {activePet.species} • {activePet.breed} • {activePet.age_years} •{' '}
                      {activePet.weight_kg} kg
                    </p>
                  </>
                ) : (
                  <>
                    <h2 className="text-xl font-bold text-emerald-dark">No Active Pet Yet</h2>
                    <p className="text-xs text-ink-secondary">
                      Add your first pet profile to unlock personalized tracking and AI triage.
                    </p>
                  </>
                )}
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2">
              {activePet && (
                <Link to="/profile">
                  <Button variant="outline" size="sm">
                    Manage Pet Profile
                  </Button>
                </Link>
              )}
              <Link to="/pets/new">
                <Button size="sm" leftIcon={<Plus className="h-3.5 w-3.5" />}>
                  Add Pet
                </Button>
              </Link>
              <Button
                variant="ghost"
                size="sm"
                onClick={() => void refresh()}
                leftIcon={<RefreshCw className={`h-3.5 w-3.5 ${isLoading ? 'animate-spin' : ''}`} />}
              >
                Refresh
              </Button>
            </div>
          </div>
        </Card>

        {/* Empty-pet state */}
        {!isLoading && pets.length === 0 && (
          <Card className="p-8 text-center">
            <div className="mx-auto max-w-md space-y-3">
              <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-mint-soft text-emerald-primary">
                <PawPrint className="h-6 w-6" />
              </div>
              <h3 className="text-lg font-bold text-emerald-dark">Register Your First Pet</h3>
              <p className="text-sm text-ink-secondary">
                Once you create a pet profile, health scores, feeding plans, weights, and reminders
                will appear here automatically.
              </p>
              <Link to="/pets/new" className="inline-block pt-2">
                <Button leftIcon={<Plus className="h-4 w-4" />}>Create Pet Profile</Button>
              </Link>
            </div>
          </Card>
        )}

        {/* API Error Banner */}
        {error && (
          <Card className="border-alert-rose/40 bg-alert-rose-soft p-4">
            <div className="flex items-center justify-between gap-3">
              <div className="flex items-center gap-2.5 text-sm font-medium text-alert-rose">
                <AlertCircle className="h-4 w-4 shrink-0" />
                <span>{error}</span>
              </div>
              <Button size="sm" variant="danger" onClick={() => void refresh()}>
                Retry
              </Button>
            </div>
          </Card>
        )}

        {/* Loading Skeletons */}
        {isLoading && activePet && (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <CardSkeleton />
            <CardSkeleton />
            <CardSkeleton />
            <CardSkeleton />
          </div>
        )}

        {/* Core Metrics & Cards when activePet exists */}
        {!isLoading && activePet && (
          <>
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
              <Link to="/health" className="block">
                <StatCard
                  label="Health Score"
                  value={
                    data.healthScore?.has_sufficient_data && data.healthScore.score !== null
                      ? `${data.healthScore.score} / 100`
                      : 'No Data'
                  }
                  hint={data.healthScore?.status_label ?? 'Log health or vaccine records'}
                  icon={<HeartPulse className="h-5 w-5" />}
                  accent="mint"
                />
              </Link>

              <Link to="/diet" className="block">
                <StatCard
                  label="Today's Calories"
                  value={
                    data.dietSummary?.has_schedule
                      ? `${data.dietSummary.consumed_calories} / ${data.dietSummary.target_calories}`
                      : `${data.dietSummary?.consumed_calories ?? 0} kcal`
                  }
                  hint={data.dietSummary?.message ?? 'No feeding schedule set'}
                  icon={<Utensils className="h-5 w-5" />}
                  accent="amber"
                />
              </Link>

              <Link to="/diet/weight" className="block">
                <StatCard
                  label="Weight & Trend"
                  value={`${data.weightOverview?.current_weight || activePet.weight_kg} kg`}
                  hint={
                    weightDelta !== null
                      ? `${weightDelta >= 0 ? '+' : ''}${weightDelta} kg vs previous (${data.weightOverview?.status})`
                      : data.weightOverview?.target_weight
                        ? `Target: ${data.weightOverview.target_weight} kg`
                        : 'Log entries in Weight Tracker'
                  }
                  icon={<Activity className="h-5 w-5" />}
                  accent="sky"
                />
              </Link>

              <Link to="/reminders/vaccinations" className="block">
                <StatCard
                  label="Upcoming Alerts"
                  value={
                    data.vaccinations.length +
                    data.medications.filter((m) => Boolean(m.is_active)).length +
                    data.appointments.filter((a) => a.status === 'Scheduled').length
                  }
                  hint={`${data.vaccinations.length} vaccines • ${data.medications.length} meds`}
                  icon={<Syringe className="h-5 w-5" />}
                  accent="emerald"
                />
              </Link>
            </div>

            {/* Quick Navigation Grid */}
            <Card>
              <CardHeader>
                <div>
                  <CardTitle>Quick Module Navigation</CardTitle>
                  <CardDescription>Jump directly into any feature for {activePet.name}</CardDescription>
                </div>
              </CardHeader>
              <CardContent className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 md:grid-cols-5">
                {quickModules.map((mod) => {
                  const Icon = mod.icon
                  return (
                    <Link
                      key={mod.to}
                      to={mod.to}
                      className="flex items-center gap-2.5 rounded-xl border border-border-subtle bg-soft-bg p-3 transition-colors hover:border-mint-sage hover:bg-mint-soft/50"
                    >
                      <span className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-lg ${mod.color}`}>
                        <Icon className="h-4 w-4" />
                      </span>
                      <span className="text-xs font-semibold text-ink-primary">{mod.label}</span>
                    </Link>
                  )
                })}
              </CardContent>
            </Card>

            {/* Row 1: Feeding Schedule + Meal History */}
            <div className="grid gap-6 lg:grid-cols-2">
              <Card>
                <CardHeader>
                  <div>
                    <CardTitle>Today&apos;s Feeding Schedule</CardTitle>
                    <CardDescription>{data.dietSummary?.label ?? 'Planned daily meals'}</CardDescription>
                  </div>
                  <Link to="/diet" className="text-xs font-semibold text-emerald-primary hover:underline">
                    Manage
                  </Link>
                </CardHeader>
                <CardContent className="space-y-2.5">
                  {data.feedingSchedule.length === 0 ? (
                    <p className="text-sm text-ink-muted">No feeding schedule entries configured yet.</p>
                  ) : (
                    data.feedingSchedule.map((sched) => (
                      <div
                        key={sched.id}
                        className="flex items-center justify-between gap-3 rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2.5"
                      >
                        <div>
                          <p className="text-sm font-semibold text-emerald-dark">
                            {sched.meal_name} • {sched.scheduled_time}
                          </p>
                          <p className="text-xs text-ink-secondary">
                            {sched.food_name || sched.meal_description} ({sched.calories} kcal)
                          </p>
                        </div>
                        <Button
                          size="sm"
                          variant={sched.is_reminder_enabled ? 'secondary' : 'outline'}
                          onClick={() => void handleToggleSchedule(sched.id)}
                        >
                          {sched.is_reminder_enabled ? 'Alert On' : 'Alert Off'}
                        </Button>
                      </div>
                    ))
                  )}
                </CardContent>
              </Card>

              <Card>
                <CardHeader>
                  <div>
                    <CardTitle>Recent Meal History</CardTitle>
                    <CardDescription>
                      {data.dietSummary?.has_schedule
                        ? `${data.dietSummary.progress_percentage}% of daily target (${data.dietSummary.remaining_calories} kcal remaining)`
                        : 'Logged meals for active pet'}
                    </CardDescription>
                  </div>
                  <Link to="/diet" className="text-xs font-semibold text-emerald-primary hover:underline">
                    Log Meal
                  </Link>
                </CardHeader>
                <CardContent className="space-y-2.5">
                  {data.meals.length === 0 ? (
                    <p className="text-sm text-ink-muted">No meals logged for {activePet.name} yet.</p>
                  ) : (
                    data.meals.slice(0, 4).map((meal) => (
                      <div
                        key={meal.id}
                        className="flex items-center justify-between gap-3 rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2.5"
                      >
                        <div>
                          <p className="text-sm font-semibold text-ink-primary">{meal.food_item}</p>
                          <p className="text-xs text-ink-secondary">
                            {meal.portion_size} • {meal.meal_time}
                            {meal.calories != null ? ` • ${meal.calories} kcal` : ''}
                          </p>
                        </div>
                        <Badge
                          variant={
                            meal.safety_status === 'SAFE'
                              ? 'emerald'
                              : meal.safety_status === 'TOXIC'
                                ? 'rose'
                                : 'neutral'
                          }
                        >
                          {meal.safety_status}
                        </Badge>
                      </div>
                    ))
                  )}
                </CardContent>
              </Card>
            </div>

            {/* Row 2: Vaccinations, Medications, Grooming & Appointments */}
            <div className="grid gap-6 md:grid-cols-2">
              <Card>
                <CardHeader>
                  <div>
                    <CardTitle>Vaccination Reminders</CardTitle>
                    <CardDescription>Due dates &amp; booster status</CardDescription>
                  </div>
                  <Link
                    to="/reminders/vaccinations"
                    className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-primary hover:underline"
                  >
                    View all <ArrowRight className="h-3 w-3" />
                  </Link>
                </CardHeader>
                <CardContent className="space-y-2">
                  {data.vaccinations.length === 0 ? (
                    <p className="text-sm text-ink-muted">No vaccination reminders saved.</p>
                  ) : (
                    data.vaccinations.slice(0, 3).map((v) => (
                      <div
                        key={v.id}
                        className="flex items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2.5"
                      >
                        <div>
                          <p className="text-sm font-semibold text-ink-primary">{v.vaccine_name}</p>
                          <p className="text-xs text-ink-secondary">Next Due: {v.next_due_date}</p>
                        </div>
                        <Badge
                          variant={
                            v.status === 'Overdue'
                              ? 'rose'
                              : v.status === 'Due Soon'
                                ? 'amber'
                                : 'emerald'
                          }
                        >
                          {v.status ?? 'Upcoming'}
                        </Badge>
                      </div>
                    ))
                  )}
                </CardContent>
              </Card>

              <Card>
                <CardHeader>
                  <div>
                    <CardTitle>Medication Reminders</CardTitle>
                    <CardDescription>Active prescription schedule</CardDescription>
                  </div>
                  <Link
                    to="/reminders/medications"
                    className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-primary hover:underline"
                  >
                    View all <ArrowRight className="h-3 w-3" />
                  </Link>
                </CardHeader>
                <CardContent className="space-y-2">
                  {data.medications.length === 0 ? (
                    <p className="text-sm text-ink-muted">No medication schedules configured.</p>
                  ) : (
                    data.medications.slice(0, 3).map((m) => (
                      <div
                        key={m.id}
                        className="flex items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2.5"
                      >
                        <div>
                          <p className="text-sm font-semibold text-ink-primary">{m.medicine_name}</p>
                          <p className="text-xs text-ink-secondary">
                            {m.dosage} • {m.frequency} • {m.scheduled_time}
                          </p>
                        </div>
                        <Badge variant={m.status === 'Active' ? 'emerald' : 'neutral'}>{m.status}</Badge>
                      </div>
                    ))
                  )}
                </CardContent>
              </Card>

              <Card>
                <CardHeader>
                  <div>
                    <CardTitle>Grooming &amp; Care Tasks</CardTitle>
                    <CardDescription>Daily care &amp; grooming schedule</CardDescription>
                  </div>
                  <Link
                    to="/care"
                    className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-primary hover:underline"
                  >
                    View all <ArrowRight className="h-3 w-3" />
                  </Link>
                </CardHeader>
                <CardContent className="space-y-2">
                  {data.careReminders.length === 0 && data.groomingReminders.length === 0 ? (
                    <p className="text-sm text-ink-muted">No grooming or care reminders scheduled.</p>
                  ) : (
                    <>
                      {data.careReminders.slice(0, 2).map((c) => (
                        <button
                          key={`care-${c.id}`}
                          type="button"
                          onClick={() => void handleToggleCare(c.id)}
                          className="flex w-full items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2.5 text-left transition-colors hover:border-mint-sage cursor-pointer"
                        >
                          <div className="flex items-center gap-2.5">
                            {c.is_completed ? (
                              <CheckCircle2 className="h-4 w-4 text-mint-sage" />
                            ) : (
                              <Circle className="h-4 w-4 text-ink-muted" />
                            )}
                            <div>
                              <p
                                className={`text-sm font-semibold ${
                                  c.is_completed ? 'line-through text-ink-muted' : 'text-ink-primary'
                                }`}
                              >
                                {c.title}
                              </p>
                              <p className="text-xs text-ink-secondary">
                                {c.category} • {c.reminder_time}
                              </p>
                            </div>
                          </div>
                        </button>
                      ))}
                      {data.groomingReminders.slice(0, 2).map((g) => (
                        <div
                          key={`groom-${g.id}`}
                          className="flex items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2.5"
                        >
                          <div>
                            <p className="text-sm font-semibold text-ink-primary">{g.activity}</p>
                            <p className="text-xs text-ink-secondary">
                              {g.reminder_date} • {g.reminder_time}
                            </p>
                          </div>
                          <Badge variant={g.status === 'Completed' ? 'emerald' : 'sky'}>{g.status}</Badge>
                        </div>
                      ))}
                    </>
                  )}
                </CardContent>
              </Card>

              <Card>
                <CardHeader>
                  <div>
                    <CardTitle>Veterinary Appointments</CardTitle>
                    <CardDescription>Upcoming clinic &amp; grooming visits</CardDescription>
                  </div>
                  <Link
                    to="/reminders/appointments"
                    className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-primary hover:underline"
                  >
                    View all <ArrowRight className="h-3 w-3" />
                  </Link>
                </CardHeader>
                <CardContent className="space-y-2">
                  {data.appointments.length === 0 ? (
                    <p className="text-sm text-ink-muted">No appointments scheduled.</p>
                  ) : (
                    data.appointments.slice(0, 3).map((a) => (
                      <div
                        key={a.id}
                        className="flex items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2.5"
                      >
                        <div>
                          <p className="text-sm font-semibold text-ink-primary">{a.title}</p>
                          <p className="text-xs text-ink-secondary">
                            {a.appointment_date} at {a.appointment_time}
                            {a.clinic_or_vet ? ` • ${a.clinic_or_vet}` : ''}
                          </p>
                        </div>
                        <Badge variant={a.status === 'Completed' ? 'emerald' : a.status === 'Cancelled' ? 'rose' : 'sky'}>
                          {a.status}
                        </Badge>
                      </div>
                    ))
                  )}
                </CardContent>
              </Card>
            </div>

            {/* Row 3: Weight History & Recent Health Activities */}
            <div className="grid gap-6 md:grid-cols-2">
              <Card>
                <CardHeader>
                  <div>
                    <CardTitle>Recent Weight History</CardTitle>
                    <CardDescription>
                      Current: {data.weightOverview?.current_weight || activePet.weight_kg} kg
                      {data.weightOverview?.target_weight
                        ? ` • Target: ${data.weightOverview.target_weight} kg`
                        : ''}
                    </CardDescription>
                  </div>
                  <Link
                    to="/diet/weight"
                    className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-primary hover:underline"
                  >
                    Track Weight <ArrowRight className="h-3 w-3" />
                  </Link>
                </CardHeader>
                <CardContent className="space-y-2">
                  {weightHistory.length === 0 ? (
                    <p className="text-sm text-ink-muted">No weight entries logged yet.</p>
                  ) : (
                    weightHistory.slice(0, 4).map((w) => (
                      <div
                        key={w.id}
                        className="flex items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2"
                      >
                        <span className="text-xs font-medium text-ink-secondary">{w.recorded_date}</span>
                        <span className="text-sm font-bold text-emerald-dark">{w.weight_kg} kg</span>
                      </div>
                    ))
                  )}
                </CardContent>
              </Card>

              <Card>
                <CardHeader>
                  <div>
                    <CardTitle>Recent Health Activities</CardTitle>
                    <CardDescription>Checkups, symptoms &amp; vet visits</CardDescription>
                  </div>
                  <Link
                    to="/health"
                    className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-primary hover:underline"
                  >
                    Health Hub <ArrowRight className="h-3 w-3" />
                  </Link>
                </CardHeader>
                <CardContent className="space-y-2">
                  {data.healthRecords.length === 0 ? (
                    <p className="text-sm text-ink-muted">No health records logged yet.</p>
                  ) : (
                    data.healthRecords.slice(0, 4).map((hr) => (
                      <div
                        key={hr.id}
                        className="flex items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2.5"
                      >
                        <div>
                          <p className="text-sm font-semibold text-ink-primary">{hr.title}</p>
                          <p className="text-xs text-ink-secondary">
                            {hr.record_type} • {hr.recorded_date}
                          </p>
                        </div>
                        <Badge
                          variant={
                            hr.severity === 'Severe'
                              ? 'rose'
                              : hr.severity === 'Moderate'
                                ? 'amber'
                                : 'emerald'
                          }
                        >
                          {hr.severity}
                        </Badge>
                      </div>
                    ))
                  )}
                </CardContent>
              </Card>
            </div>
          </>
        )}
      </div>
    </AppShell>
  )
}
