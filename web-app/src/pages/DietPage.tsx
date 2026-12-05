import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Activity, Bell, BellOff, Edit2, Plus, ShieldCheck, Trash2, Utensils } from 'lucide-react'
import { Link } from 'react-router-dom'
import {
  Badge,
  Button,
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
  Dialog,
  Input,
  Select,
  useToast,
} from '@/components/ui'
import { AppShell } from '@/layouts/AppShell'
import { dietService, getApiErrorMessage } from '@/services'
import type { DietSummary, MealEntry, MealSchedule } from '@/services/dietService'
import { usePets } from '@/store/PetContext'

export function DietPage() {
  const { activePet } = usePets()
  const { showToast } = useToast()

  const [summary, setSummary] = useState<DietSummary | null>(null)
  const [schedules, setSchedules] = useState<MealSchedule[]>([])
  const [meals, setMeals] = useState<MealEntry[]>([])

  // Food Analyzer & Meal Logger state
  const [foodItem, setFoodItem] = useState('')
  const [portionQty, setPortionQty] = useState('1')
  const [portionUnit, setPortionUnit] = useState('cups')
  const [mealTime, setMealTime] = useState('12:00 PM')
  const [analysis, setAnalysis] = useState<Record<string, unknown> | null>(null)
  const [analyzing, setAnalyzing] = useState(false)
  const [loggingMeal, setLoggingMeal] = useState(false)

  // Schedule Modal state
  const [schedOpen, setSchedOpen] = useState(false)
  const [schedMealName, setSchedMealName] = useState('Breakfast')
  const [schedTime, setSchedTime] = useState('08:00 AM')
  const [schedFood, setSchedFood] = useState('')
  const [schedQty, setSchedQty] = useState('1 cup')
  const [schedCalories, setSchedCalories] = useState('')
  const [savingSched, setSavingSched] = useState(false)

  // Edit Meal Modal state
  const [editMealOpen, setEditMealOpen] = useState(false)
  const [editingMeal, setEditingMeal] = useState<MealEntry | null>(null)
  const [editFood, setEditFood] = useState('')
  const [editQty, setEditQty] = useState('1')
  const [editUnit, setEditUnit] = useState('g')
  const [editTime, setEditTime] = useState('12:00 PM')
  const [savingEditMeal, setSavingEditMeal] = useState(false)

  const loadDietData = useCallback(async () => {
    if (!activePet) {
      setSummary(null)
      setSchedules([])
      setMeals([])
      return
    }
    const petId = activePet.id
    await Promise.all([
      dietService.summary(petId).then(setSummary).catch(() => {}),
      dietService.getSchedule(petId).then(setSchedules).catch(() => {}),
      dietService.getMeals(petId).then(setMeals).catch(() => {}),
    ])
  }, [activePet])

  useEffect(() => {
    void loadDietData()
  }, [loadDietData])

  const handleAnalyzeFood = async () => {
    if (!foodItem.trim()) return
    setAnalyzing(true)
    try {
      const res = await dietService.analyzeFood({
        food_name: foodItem.trim(),
        portion_quantity: Number(portionQty) || 1,
        portion_unit: portionUnit,
        species: activePet?.species,
        pet_id: activePet?.id,
      })
      setAnalysis(res)
    } catch (err) {
      showToast({ title: 'Food check failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setAnalyzing(false)
    }
  }

  const handleLogMeal = async (e: FormEvent) => {
    e.preventDefault()
    if (!activePet || !foodItem.trim()) return
    setLoggingMeal(true)
    try {
      await dietService.logMeal({
        pet_id: activePet.id,
        food_item: foodItem.trim(),
        portion_quantity: Number(portionQty) || 1,
        portion_unit: portionUnit,
        meal_time: mealTime.trim() || '12:00 PM',
      })
      setFoodItem('')
      setAnalysis(null)
      showToast({ title: 'Meal logged', variant: 'success' })
      await loadDietData()
    } catch (err) {
      showToast({ title: 'Could not log meal', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setLoggingMeal(false)
    }
  }

  const openEditMeal = (meal: MealEntry) => {
    setEditingMeal(meal)
    setEditFood(meal.food_item)
    setEditQty(String(meal.portion_quantity ?? 1))
    setEditUnit(meal.portion_unit || 'g')
    setEditTime(meal.meal_time || '12:00 PM')
    setEditMealOpen(true)
  }

  const handleUpdateMeal = async (e: FormEvent) => {
    e.preventDefault()
    if (!editingMeal || !editFood.trim()) return
    setSavingEditMeal(true)
    try {
      await dietService.updateMeal(editingMeal.id, {
        food_item: editFood.trim(),
        portion_quantity: Number(editQty) || 1,
        portion_unit: editUnit,
        meal_time: editTime.trim() || '12:00 PM',
        pet_species: activePet?.species,
      })
      setEditMealOpen(false)
      setEditingMeal(null)
      showToast({ title: 'Meal updated & re-analyzed', variant: 'success' })
      await loadDietData()
    } catch (err) {
      showToast({ title: 'Update failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSavingEditMeal(false)
    }
  }

  const handleDeleteMeal = async (id: number) => {
    try {
      await dietService.deleteMeal(id)
      await loadDietData()
      showToast({ title: 'Meal deleted', variant: 'info' })
    } catch (err) {
      showToast({ title: 'Delete failed', description: getApiErrorMessage(err), variant: 'error' })
    }
  }

  const handleSaveSchedule = async (e: FormEvent) => {
    e.preventDefault()
    if (!activePet) return
    setSavingSched(true)
    try {
      await dietService.createSchedule({
        pet_id: activePet.id,
        meal_name: schedMealName,
        scheduled_time: schedTime.trim(),
        food_name: schedFood.trim(),
        food_quantity: schedQty.trim(),
        calories: schedCalories ? Number(schedCalories) : 0,
      })
      setSchedOpen(false)
      setSchedFood('')
      setSchedCalories('')
      showToast({ title: 'Feeding schedule saved', variant: 'success' })
      await loadDietData()
    } catch (err) {
      showToast({ title: 'Save failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSavingSched(false)
    }
  }

  const handleToggleSched = async (id: number) => {
    try {
      await dietService.toggleScheduleReminder(id)
      await loadDietData()
    } catch {
      showToast({ title: 'Failed to toggle alert', variant: 'error' })
    }
  }

  const handleDeleteSched = async (id: number) => {
    try {
      await dietService.deleteSchedule(id)
      await loadDietData()
      showToast({ title: 'Schedule removed', variant: 'info' })
    } catch {
      showToast({ title: 'Delete failed', variant: 'error' })
    }
  }

  return (
    <AppShell pageTitle="Diet & Nutrition">
      <div className="space-y-6">
        {/* Top Calorie Progress + Quick Links */}
        <Card className="p-5 sm:p-6">
          <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-mint-sage">
                Daily Nutrition ({activePet?.name ?? 'No Active Pet'})
              </p>
              <h2 className="mt-1 text-2xl font-bold text-emerald-dark">
                {summary?.label ?? '0 kcal / day'}
              </h2>
              <p className="mt-0.5 text-xs text-ink-secondary">{summary?.message ?? ''}</p>
            </div>
            <div className="flex flex-wrap gap-2">
              <Link to="/diet/foods">
                <Button variant="outline" size="sm" leftIcon={<ShieldCheck className="h-3.5 w-3.5" />}>
                  Safe vs Toxic Foods
                </Button>
              </Link>
              <Link to="/diet/weight">
                <Button variant="outline" size="sm" leftIcon={<Activity className="h-3.5 w-3.5" />}>
                  Weight Tracker
                </Button>
              </Link>
            </div>
          </div>

          {summary?.has_schedule && (
            <div className="mt-4 h-2.5 w-full overflow-hidden rounded-full bg-soft-bg border border-border-subtle">
              <div
                className="h-full rounded-full bg-emerald-primary transition-all duration-300"
                style={{ width: `${Math.min(100, summary.progress_percentage)}%` }}
              />
            </div>
          )}
        </Card>

        {/* Log Meal + Live Food Safety Check */}
        {activePet && (
          <Card>
            <CardHeader>
              <div>
                <CardTitle>Log Meal &amp; Check Food Safety</CardTitle>
                <CardDescription>
                  Checks species safety ({activePet.species}) &amp; calorie estimates via PHP Nutrition Service
                </CardDescription>
              </div>
            </CardHeader>
            <CardContent className="space-y-4">
              <form onSubmit={handleLogMeal} className="grid gap-3 sm:grid-cols-4 items-end">
                <Input
                  label="Food Item"
                  placeholder="e.g. Carrots, Chicken, Kibble"
                  value={foodItem}
                  onChange={(e) => setFoodItem(e.target.value)}
                  required
                  requiredMark
                />
                <Input
                  label="Quantity"
                  type="number"
                  step="0.25"
                  min="0.1"
                  value={portionQty}
                  onChange={(e) => setPortionQty(e.target.value)}
                  required
                />
                <Select
                  label="Unit"
                  value={portionUnit}
                  onChange={(e) => setPortionUnit(e.target.value)}
                  options={[
                    { value: 'cups', label: 'cups' },
                    { value: 'g', label: 'grams (g)' },
                    { value: 'pieces', label: 'pieces' },
                    { value: 'tbsp', label: 'tbsp' },
                    { value: 'tsp', label: 'tsp' },
                  ]}
                />
                <Input
                  label="Time"
                  value={mealTime}
                  onChange={(e) => setMealTime(e.target.value)}
                  placeholder="12:30 PM"
                />
                <div className="sm:col-span-4 flex flex-wrap gap-2">
                  <Button type="button" variant="secondary" loading={analyzing} onClick={() => void handleAnalyzeFood()}>
                    Analyze Safety &amp; Calories
                  </Button>
                  <Button type="submit" loading={loggingMeal} leftIcon={<Utensils className="h-4 w-4" />}>
                    Log Meal
                  </Button>
                </div>
              </form>

              {analysis && (
                <div
                  className={[
                    'rounded-xl border p-3.5 text-xs space-y-1',
                    analysis.safety_status === 'TOXIC'
                      ? 'border-alert-rose/40 bg-alert-rose-soft text-alert-rose'
                      : analysis.safety_status === 'SAFE'
                        ? 'border-mint-sage/40 bg-mint-soft text-emerald-dark'
                        : 'border-border-subtle bg-soft-bg text-ink-primary',
                  ].join(' ')}
                >
                  <div className="flex items-center justify-between font-bold">
                    <span>
                      {String(analysis.food_name)} for {String(analysis.species)}
                    </span>
                    <Badge
                      variant={
                        analysis.safety_status === 'TOXIC'
                          ? 'rose'
                          : analysis.safety_status === 'SAFE'
                            ? 'emerald'
                            : 'neutral'
                      }
                    >
                      {String(analysis.safety_status)}
                    </Badge>
                  </div>
                  <p>{String(analysis.safety_warning ?? '')}</p>
                  {analysis.estimated_calories != null && (
                    <p className="font-semibold">Estimated Calories: {String(analysis.estimated_calories)} kcal</p>
                  )}
                </div>
              )}
            </CardContent>
          </Card>
        )}

        {/* Schedules + Logged Meals */}
        <div className="grid gap-6 lg:grid-cols-2">
          <Card>
            <CardHeader>
              <div>
                <CardTitle>Daily Feeding Schedule ({schedules.length})</CardTitle>
                <CardDescription>Planned meals &amp; daily calorie target</CardDescription>
              </div>
              {activePet && (
                <Button size="sm" leftIcon={<Plus className="h-3.5 w-3.5" />} onClick={() => setSchedOpen(true)}>
                  Add Slot
                </Button>
              )}
            </CardHeader>
            <CardContent className="space-y-2.5">
              {schedules.length === 0 ? (
                <p className="text-sm text-ink-muted">No feeding schedule configured yet.</p>
              ) : (
                schedules.map((s) => (
                  <div
                    key={s.id}
                    className="flex items-center justify-between gap-2 rounded-xl border border-border-subtle bg-soft-bg p-3"
                  >
                    <div>
                      <p className="text-sm font-bold text-emerald-dark">
                        {s.meal_name} • {s.scheduled_time}
                      </p>
                      <p className="text-xs text-ink-secondary">
                        {s.food_name || s.meal_description} • {s.calories} kcal
                      </p>
                    </div>
                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        onClick={() => void handleToggleSched(s.id)}
                        title="Toggle reminder"
                        className="rounded-lg p-1.5 text-mint-sage hover:bg-mint-soft cursor-pointer"
                      >
                        {s.is_reminder_enabled ? <Bell className="h-4 w-4" /> : <BellOff className="h-4 w-4 text-ink-muted" />}
                      </button>
                      <button
                        type="button"
                        onClick={() => void handleDeleteSched(s.id)}
                        title="Delete slot"
                        className="rounded-lg p-1.5 text-alert-rose hover:bg-alert-rose-soft cursor-pointer"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  </div>
                ))
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <div>
                <CardTitle>Logged Meals ({meals.length})</CardTitle>
                <CardDescription>Recorded meals &amp; safety checks</CardDescription>
              </div>
            </CardHeader>
            <CardContent className="space-y-2.5">
              {meals.length === 0 ? (
                <p className="text-sm text-ink-muted">No meals logged yet.</p>
              ) : (
                meals.map((m) => (
                  <div
                    key={m.id}
                    className="flex items-center justify-between gap-2 rounded-xl border border-border-subtle bg-soft-bg p-3"
                  >
                    <div>
                      <div className="flex items-center gap-2">
                        <span className="text-sm font-semibold text-ink-primary">{m.food_item}</span>
                        <Badge
                          variant={
                            m.safety_status === 'SAFE'
                              ? 'emerald'
                              : m.safety_status === 'TOXIC'
                                ? 'rose'
                                : 'amber'
                          }
                        >
                          {m.safety_status}
                        </Badge>
                      </div>
                      <p className="text-xs text-ink-secondary">
                        {m.portion_size} • {m.meal_time}
                        {m.calories != null ? ` • ${m.calories} kcal` : ''}
                      </p>
                    </div>
                    <div className="flex items-center gap-1">
                      <button
                        type="button"
                        onClick={() => openEditMeal(m)}
                        aria-label="Edit meal"
                        className="rounded-lg p-1.5 text-ink-secondary hover:bg-mint-soft hover:text-emerald-dark cursor-pointer"
                      >
                        <Edit2 className="h-4 w-4" />
                      </button>
                      <button
                        type="button"
                        onClick={() => void handleDeleteMeal(m.id)}
                        aria-label="Delete meal"
                        className="rounded-lg p-1.5 text-alert-rose hover:bg-alert-rose-soft cursor-pointer"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  </div>
                ))
              )}
            </CardContent>
          </Card>
        </div>
      </div>

      <Dialog
        open={schedOpen}
        onClose={() => setSchedOpen(false)}
        title="Add Feeding Schedule Slot"
        footer={
          <>
            <Button variant="outline" size="sm" onClick={() => setSchedOpen(false)}>
              Cancel
            </Button>
            <Button size="sm" loading={savingSched} type="submit" form="sched-form">
              Save Slot
            </Button>
          </>
        }
      >
        <form id="sched-form" onSubmit={handleSaveSchedule} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Select
              label="Meal"
              value={schedMealName}
              onChange={(e) => setSchedMealName(e.target.value)}
              options={[
                { value: 'Breakfast', label: 'Breakfast' },
                { value: 'Lunch', label: 'Lunch' },
                { value: 'Evening Snacks', label: 'Evening Snacks' },
                { value: 'Dinner', label: 'Dinner' },
              ]}
            />
            <Input label="Scheduled Time" value={schedTime} onChange={(e) => setSchedTime(e.target.value)} required requiredMark />
          </div>
          <Input label="Food Name" value={schedFood} onChange={(e) => setSchedFood(e.target.value)} placeholder="Premium Kibble / Timothy Hay" required requiredMark />
          <div className="grid gap-3 sm:grid-cols-2">
            <Input label="Quantity" value={schedQty} onChange={(e) => setSchedQty(e.target.value)} placeholder="1 cup" />
            <Input label="Calories (auto if blank)" type="number" value={schedCalories} onChange={(e) => setSchedCalories(e.target.value)} placeholder="e.g. 300" />
          </div>
        </form>
      </Dialog>

      <Dialog
        open={editMealOpen}
        onClose={() => setEditMealOpen(false)}
        title="Edit Logged Meal"
        footer={
          <>
            <Button variant="outline" size="sm" onClick={() => setEditMealOpen(false)}>
              Cancel
            </Button>
            <Button size="sm" loading={savingEditMeal} type="submit" form="edit-meal-form">
              Save Changes
            </Button>
          </>
        }
      >
        <form id="edit-meal-form" onSubmit={handleUpdateMeal} className="space-y-3">
          <Input
            label="Food Name"
            value={editFood}
            onChange={(e) => setEditFood(e.target.value)}
            required
            requiredMark
          />
          <div className="grid gap-3 sm:grid-cols-2">
            <Input
              label="Quantity"
              type="number"
              step="0.1"
              min="0.1"
              value={editQty}
              onChange={(e) => setEditQty(e.target.value)}
              required
              requiredMark
            />
            <Select
              label="Unit"
              value={editUnit}
              onChange={(e) => setEditUnit(e.target.value)}
              options={[
                { value: 'cups', label: 'cups' },
                { value: 'g', label: 'grams (g)' },
                { value: 'pieces', label: 'pieces' },
                { value: 'tbsp', label: 'tbsp' },
                { value: 'tsp', label: 'tsp' },
              ]}
            />
          </div>
          <Input
            label="Meal Time"
            value={editTime}
            onChange={(e) => setEditTime(e.target.value)}
            required
            requiredMark
          />
        </form>
      </Dialog>
    </AppShell>
  )
}
