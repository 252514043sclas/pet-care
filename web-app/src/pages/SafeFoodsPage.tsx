import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { ArrowLeft, CalendarClock, Edit2, PawPrint, Plus, Search, ShieldCheck, Trash2, Utensils } from 'lucide-react'
import { Link } from 'react-router-dom'
import {
  Badge,
  Button,
  Card,
  CardContent,
  CardSkeleton,
  Dialog,
  Input,
  Select,
  useToast,
} from '@/components/ui'
import { useDebounce } from '@/hooks/useDebounce'
import { AppShell } from '@/layouts/AppShell'
import { dietService, getApiErrorMessage } from '@/services'
import type { MealEntry } from '@/services/dietService'
import { useAuth } from '@/store/AuthContext'
import { usePets } from '@/store/PetContext'

const PORTION_UNITS = [
  { value: 'g', label: 'grams (g)' },
  { value: 'cups', label: 'cups' },
  { value: 'pieces', label: 'pieces' },
  { value: 'tbsp', label: 'tbsp' },
  { value: 'tsp', label: 'tsp' },
]

export function SafeFoodsPage() {
  const { user } = useAuth()
  const { activePet } = usePets()
  const { showToast } = useToast()

  const [meals, setMeals] = useState<MealEntry[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [filter, setFilter] = useState<'all' | 'safe' | 'toxic'>('all')
  const [query, setQuery] = useState('')
  const debouncedQuery = useDebounce(query, 200)

  // Add / Edit Meal modal state (operates directly on the same MySQL meal_entries table)
  const [modalOpen, setModalOpen] = useState(false)
  const [editingMeal, setEditingMeal] = useState<MealEntry | null>(null)
  const [foodItem, setFoodItem] = useState('')
  const [portionQty, setPortionQty] = useState('1')
  const [portionUnit, setPortionUnit] = useState('g')
  const [mealTime, setMealTime] = useState('12:30 PM')
  const [saving, setSaving] = useState(false)

  const loadMeals = useCallback(async () => {
    if (!user?.id || !activePet?.id) {
      setMeals([])
      setError(null)
      setLoading(false)
      return
    }

    setLoading(true)
    setError(null)
    try {
      const list = await dietService.getMeals(activePet.id)
      setMeals(list)
    } catch (err) {
      setMeals([])
      setError(getApiErrorMessage(err, 'Failed to load logged meal safety analysis'))
    } finally {
      setLoading(false)
    }
  }, [user?.id, activePet?.id])

  useEffect(() => {
    setMeals([])
    void loadMeals()
  }, [loadMeals])

  const openAddModal = () => {
    setEditingMeal(null)
    setFoodItem('')
    setPortionQty('100')
    setPortionUnit('g')
    setMealTime('12:30 PM')
    setModalOpen(true)
  }

  const openEditModal = (meal: MealEntry) => {
    setEditingMeal(meal)
    setFoodItem(meal.food_item)
    setPortionQty(String(meal.portion_quantity ?? 1))
    setPortionUnit(meal.portion_unit || 'g')
    setMealTime(meal.meal_time || '12:30 PM')
    setModalOpen(true)
  }

  const handleSaveMeal = async (e: FormEvent) => {
    e.preventDefault()
    if (!activePet || !foodItem.trim()) return
    setSaving(true)
    try {
      if (editingMeal) {
        await dietService.updateMeal(editingMeal.id, {
          food_item: foodItem.trim(),
          portion_quantity: Number(portionQty) || 1,
          portion_unit: portionUnit,
          meal_time: mealTime.trim() || '12:30 PM',
          pet_species: activePet.species,
        })
        showToast({ title: 'Meal updated & safety re-analyzed', variant: 'success' })
      } else {
        await dietService.logMeal({
          pet_id: activePet.id,
          food_item: foodItem.trim(),
          portion_quantity: Number(portionQty) || 1,
          portion_unit: portionUnit,
          meal_time: mealTime.trim() || '12:30 PM',
        })
        showToast({ title: 'Meal logged & analyzed', variant: 'success' })
      }
      setModalOpen(false)
      await loadMeals()
    } catch (err) {
      showToast({ title: 'Could not save meal', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSaving(false)
    }
  }

  const handleDeleteMeal = async (id: number) => {
    try {
      await dietService.deleteMeal(id)
      showToast({ title: 'Meal safety record removed', variant: 'info' })
      await loadMeals()
    } catch (err) {
      showToast({ title: 'Delete failed', description: getApiErrorMessage(err), variant: 'error' })
    }
  }

  const filtered = meals.filter((m) => {
    const status = (m.safety_status ?? 'UNKNOWN').toUpperCase()
    if (filter === 'safe' && status !== 'SAFE') return false
    if (filter === 'toxic' && status !== 'TOXIC') return false

    const q = debouncedQuery.trim().toLowerCase()
    if (!q) return true
    return (
      m.food_item.toLowerCase().includes(q) ||
      (m.safety_warning ?? '').toLowerCase().includes(q) ||
      (m.pet_name ?? activePet?.name ?? '').toLowerCase().includes(q) ||
      status.toLowerCase().includes(q)
    )
  })

  return (
    <AppShell pageTitle="Safe vs. Toxic Foods">
      <div className="space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap items-center gap-3">
            <Link
              to="/diet"
              className="inline-flex items-center gap-1.5 text-xs font-semibold text-ink-secondary hover:text-emerald-primary"
            >
              <ArrowLeft className="h-3.5 w-3.5" />
              Back to Diet
            </Link>
            {activePet && (
              <span className="inline-flex items-center gap-1.5 rounded-full border border-border-subtle bg-warm-pearl px-3 py-1 text-xs font-semibold text-emerald-dark">
                <PawPrint className="h-3.5 w-3.5 text-mint-sage" />
                {activePet.name} ({activePet.species})
              </span>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <div className="flex gap-1.5">
              {(['all', 'safe', 'toxic'] as const).map((tab) => (
                <button
                  key={tab}
                  type="button"
                  onClick={() => setFilter(tab)}
                  className={[
                    'rounded-full px-3 py-1 text-xs font-semibold capitalize cursor-pointer transition-colors',
                    filter === tab
                      ? 'bg-emerald-primary text-white'
                      : 'border border-border-subtle bg-warm-pearl text-ink-secondary hover:bg-mint-soft',
                  ].join(' ')}
                >
                  {tab}
                </button>
              ))}
            </div>

            {activePet && (
              <Button size="sm" leftIcon={<Plus className="h-3.5 w-3.5" />} onClick={openAddModal}>
                Log Meal
              </Button>
            )}
          </div>
        </div>

        <Input
          placeholder="Search your logged meals by food, explanation, pet, or status..."
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          leftIcon={<Search className="h-4 w-4" />}
        />

        {error && (
          <Card className="border-alert-rose/40 bg-alert-rose-soft/40 p-4 text-xs font-medium text-alert-rose">
            {error}
          </Card>
        )}

        {loading ? (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            <CardSkeleton />
            <CardSkeleton />
            <CardSkeleton />
          </div>
        ) : meals.length === 0 ? (
          <Card>
            <CardContent className="flex flex-col items-center justify-center py-12 text-center space-y-3">
              <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-mint-soft text-emerald-primary">
                <ShieldCheck className="h-6 w-6" />
              </div>
              <p className="max-w-md text-sm font-medium text-ink-primary">
                No meals logged yet. Add a meal to see its food safety analysis here.
              </p>
              <div className="flex flex-wrap justify-center gap-2 pt-1">
                {activePet ? (
                  <>
                    <Button size="sm" leftIcon={<Plus className="h-3.5 w-3.5" />} onClick={openAddModal}>
                      Log First Meal
                    </Button>
                    <Link to="/diet">
                      <Button size="sm" variant="outline" leftIcon={<Utensils className="h-3.5 w-3.5" />}>
                        Open Diet &amp; Meals
                      </Button>
                    </Link>
                  </>
                ) : (
                  <Link to="/pets/new">
                    <Button size="sm" leftIcon={<PawPrint className="h-3.5 w-3.5" />}>
                      Add Pet Profile
                    </Button>
                  </Link>
                )}
              </div>
            </CardContent>
          </Card>
        ) : filtered.length === 0 ? (
          <Card>
            <CardContent className="flex flex-col items-center justify-center py-10 text-center space-y-3">
              <p className="text-sm text-ink-secondary">
                No matching meal safety analysis records for the current filter or search.
              </p>
              <Button
                size="sm"
                variant="outline"
                onClick={() => {
                  setFilter('all')
                  setQuery('')
                }}
              >
                Reset Filters
              </Button>
            </CardContent>
          </Card>
        ) : (
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {filtered.map((meal) => {
              const status = (meal.safety_status ?? 'UNKNOWN').toUpperCase()
              const badgeVariant =
                status === 'SAFE' ? 'emerald' : status === 'TOXIC' ? 'rose' : 'amber'
              const petLabel = meal.pet_name || activePet?.name || 'Pet'
              const speciesLabel = meal.pet_species || activePet?.species
              const dateTimeLabel = [meal.meal_date, meal.meal_time].filter(Boolean).join(' • ')

              return (
                <Card key={meal.id} className="flex flex-col justify-between">
                  <CardContent className="p-4 space-y-3">
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <h3 className="text-sm font-bold text-emerald-dark break-words">
                          {meal.food_item}
                        </h3>
                        <p className="text-[11px] font-medium text-ink-muted">
                          Portion: {meal.portion_size}
                          {meal.calories != null ? ` • ${meal.calories} kcal` : ''}
                        </p>
                      </div>
                      <Badge variant={badgeVariant}>{status}</Badge>
                    </div>

                    <p className="text-xs leading-relaxed text-ink-secondary">
                      {meal.safety_warning ||
                        `Safety status ${status} evaluated for ${speciesLabel || petLabel}.`}
                    </p>

                    <div className="space-y-1 border-t border-border-subtle pt-2.5 text-[11px] text-ink-muted">
                      <div className="flex items-center gap-1.5">
                        <PawPrint className="h-3.5 w-3.5 text-mint-sage shrink-0" />
                        <span className="font-semibold text-ink-secondary">
                          {petLabel}
                          {speciesLabel ? ` (${speciesLabel})` : ''}
                        </span>
                      </div>
                      {dateTimeLabel && (
                        <div className="flex items-center gap-1.5">
                          <CalendarClock className="h-3.5 w-3.5 shrink-0" />
                          <span>{dateTimeLabel}</span>
                        </div>
                      )}
                    </div>

                    <div className="flex items-center justify-end gap-1.5 pt-1">
                      <Button
                        size="sm"
                        variant="outline"
                        onClick={() => openEditModal(meal)}
                        leftIcon={<Edit2 className="h-3.5 w-3.5" />}
                      >
                        Edit
                      </Button>
                      <Button
                        size="sm"
                        variant="danger"
                        onClick={() => void handleDeleteMeal(meal.id)}
                        leftIcon={<Trash2 className="h-3.5 w-3.5" />}
                      >
                        Delete
                      </Button>
                    </div>
                  </CardContent>
                </Card>
              )
            })}
          </div>
        )}
      </div>

      <Dialog
        open={modalOpen}
        onClose={() => setModalOpen(false)}
        title={editingMeal ? 'Edit Logged Meal' : 'Log Meal for Food Safety Analysis'}
        description={
          activePet
            ? `Analyzed automatically against ${activePet.name}'s species (${activePet.species}).`
            : undefined
        }
        footer={
          <>
            <Button variant="outline" size="sm" onClick={() => setModalOpen(false)}>
              Cancel
            </Button>
            <Button size="sm" loading={saving} type="submit" form="safe-food-meal-form">
              {editingMeal ? 'Update & Re-Analyze' : 'Save & Analyze'}
            </Button>
          </>
        }
      >
        <form id="safe-food-meal-form" onSubmit={handleSaveMeal} className="space-y-3">
          <Input
            label="Food Name"
            placeholder="e.g. Carrots, Grapes, Boiled Egg, Custom Biscuit"
            value={foodItem}
            onChange={(e) => setFoodItem(e.target.value)}
            required
            requiredMark
          />
          <div className="grid gap-3 sm:grid-cols-2">
            <Input
              label="Quantity"
              type="number"
              step="0.1"
              min="0.1"
              value={portionQty}
              onChange={(e) => setPortionQty(e.target.value)}
              required
              requiredMark
            />
            <Select
              label="Unit"
              value={portionUnit}
              onChange={(e) => setPortionUnit(e.target.value)}
              options={PORTION_UNITS}
            />
          </div>
          <Input
            label="Meal Time"
            value={mealTime}
            onChange={(e) => setMealTime(e.target.value)}
            placeholder="12:30 PM"
            required
            requiredMark
          />
        </form>
      </Dialog>
    </AppShell>
  )
}
