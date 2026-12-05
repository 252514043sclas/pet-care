import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Activity, ArrowLeft, Plus, Trash2 } from 'lucide-react'
import { Link } from 'react-router-dom'
import {
  Badge,
  Button,
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
  Input,
  useToast,
} from '@/components/ui'
import { AppShell } from '@/layouts/AppShell'
import { getApiErrorMessage, petService } from '@/services'
import type { WeightOverview } from '@/services/petService'
import { usePets } from '@/store/PetContext'

export function WeightTrackerPage() {
  const { activePet, refreshPets } = usePets()
  const { showToast } = useToast()

  const [overview, setOverview] = useState<WeightOverview | null>(null)
  const [weightKg, setWeightKg] = useState('')
  const [recordedDate, setRecordedDate] = useState(() => new Date().toISOString().slice(0, 10))
  const [notes, setNotes] = useState('')
  const [targetWeight, setTargetWeight] = useState('')
  const [saving, setSaving] = useState(false)

  const loadWeights = useCallback(async () => {
    if (!activePet) {
      setOverview(null)
      return
    }
    try {
      const res = await petService.getWeights(activePet.id)
      setOverview(res)
      if (res.target_weight != null) {
        setTargetWeight(String(res.target_weight))
      } else {
        setTargetWeight('')
      }
    } catch {
      showToast({ title: 'Unable to load weight history', variant: 'error' })
    }
  }, [activePet, showToast])

  useEffect(() => {
    void loadWeights()
  }, [loadWeights])

  const handleAddWeight = async (e: FormEvent) => {
    e.preventDefault()
    if (!activePet) return
    const val = Number(weightKg)
    if (!Number.isFinite(val) || val <= 0) return
    setSaving(true)
    try {
      await petService.addWeight(activePet.id, {
        weight_kg: val,
        recorded_date: recordedDate,
        notes: notes.trim() || undefined,
      })
      setWeightKg('')
      setNotes('')
      await Promise.all([loadWeights(), refreshPets()])
      showToast({ title: 'Weight entry saved', variant: 'success' })
    } catch (err) {
      showToast({ title: 'Save failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSaving(false)
    }
  }

  const handleSetTarget = async (e: FormEvent) => {
    e.preventDefault()
    if (!activePet) return
    const target = Number(targetWeight)
    if (!Number.isFinite(target) || target <= 0) return
    try {
      await petService.updateTargetWeight(activePet.id, target)
      await loadWeights()
      showToast({ title: 'Target weight updated', variant: 'success' })
    } catch (err) {
      showToast({ title: 'Update failed', description: getApiErrorMessage(err), variant: 'error' })
    }
  }

  const handleDelete = async (weightId: number) => {
    if (!activePet) return
    try {
      await petService.deleteWeight(activePet.id, weightId)
      await Promise.all([loadWeights(), refreshPets()])
      showToast({ title: 'Entry deleted', variant: 'info' })
    } catch {
      showToast({ title: 'Delete failed', variant: 'error' })
    }
  }

  // Chronological order for SVG line chart
  const chartPoints = [...(overview?.history ?? [])].reverse()
  const renderSparkline = () => {
    if (chartPoints.length < 2) return null
    const values = chartPoints.map((p) => Number(p.weight_kg))
    const min = Math.min(...values) * 0.95
    const max = Math.max(...values) * 1.05
    const span = Math.max(0.1, max - min)
    const width = 520
    const height = 140
    const coords = values.map((v, i) => {
      const x = (i / (values.length - 1)) * (width - 32) + 16
      const y = height - 20 - ((v - min) / span) * (height - 40)
      return `${x},${y}`
    })

    return (
      <svg viewBox={`0 0 ${width} ${height}`} className="w-full h-36 overflow-visible">
        <polyline
          fill="none"
          stroke="currentColor"
          strokeWidth="3"
          strokeLinecap="round"
          strokeLinejoin="round"
          className="text-mint-sage"
          points={coords.join(' ')}
        />
        {coords.map((pt, i) => {
          const [cx, cy] = pt.split(',')
          return (
            <circle
              key={i}
              cx={cx}
              cy={cy}
              r="4.5"
              className="fill-emerald-primary stroke-warm-pearl"
              strokeWidth="2"
            />
          )
        })}
      </svg>
    )
  }

  return (
    <AppShell pageTitle="Weight Tracker">
      <div className="space-y-6">
        <div className="flex items-center justify-between">
          <Link to="/diet" className="inline-flex items-center gap-1.5 text-xs font-semibold text-ink-secondary hover:text-emerald-primary">
            <ArrowLeft className="h-3.5 w-3.5" />
            Back to Diet
          </Link>
          {overview && <Badge variant="mint">{overview.status}</Badge>}
        </div>

        <div className="grid gap-6 lg:grid-cols-3">
          <Card className="lg:col-span-2 p-5">
            <CardHeader className="p-0 pb-4">
              <div>
                <CardTitle>Weight Trend ({activePet?.name ?? 'Pet'})</CardTitle>
                <CardDescription>
                  Current: {overview?.current_weight ?? activePet?.weight_kg ?? 0} kg
                  {overview?.target_weight != null ? ` • Goal: ${overview.target_weight} kg` : ''}
                </CardDescription>
              </div>
              <Activity className="h-5 w-5 text-mint-sage" />
            </CardHeader>
            {chartPoints.length >= 2 ? (
              renderSparkline()
            ) : (
              <div className="rounded-xl border border-dashed border-border-subtle bg-soft-bg p-6 text-center text-xs text-ink-muted">
                Log at least 2 weight entries to view the trend chart.
              </div>
            )}
          </Card>

          <Card className="p-5 space-y-4">
            <CardTitle>Target Weight Goal</CardTitle>
            <form onSubmit={handleSetTarget} className="space-y-3">
              <Input
                label="Goal (kg)"
                type="number"
                step="0.01"
                value={targetWeight}
                onChange={(e) => setTargetWeight(e.target.value)}
                placeholder="e.g. 2.0"
                required
              />
              <Button type="submit" variant="secondary" fullWidth size="sm">
                Save Goal
              </Button>
            </form>
          </Card>
        </div>

        {activePet && (
          <Card>
            <CardHeader>
              <div>
                <CardTitle>Log New Weight</CardTitle>
              </div>
            </CardHeader>
            <CardContent>
              <form onSubmit={handleAddWeight} className="grid gap-3 sm:grid-cols-4 items-end">
                <Input
                  label="Weight (kg)"
                  type="number"
                  step="0.01"
                  value={weightKg}
                  onChange={(e) => setWeightKg(e.target.value)}
                  required
                  requiredMark
                />
                <Input label="Date" type="date" value={recordedDate} onChange={(e) => setRecordedDate(e.target.value)} required />
                <Input label="Notes" value={notes} onChange={(e) => setNotes(e.target.value)} placeholder="Monthly check" />
                <Button type="submit" loading={saving} leftIcon={<Plus className="h-4 w-4" />}>
                  Add Weight
                </Button>
              </form>
            </CardContent>
          </Card>
        )}

        <Card>
          <CardHeader>
            <CardTitle>Weight History ({overview?.history.length ?? 0})</CardTitle>
          </CardHeader>
          <CardContent className="space-y-2">
            {(overview?.history ?? []).map((entry) => (
              <div key={entry.id} className="flex items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-4 py-2.5">
                <div>
                  <p className="text-sm font-bold text-emerald-dark">{entry.weight_kg} kg</p>
                  <p className="text-xs text-ink-secondary">
                    {entry.recorded_date}
                    {entry.notes ? ` • ${entry.notes}` : ''}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => void handleDelete(entry.id)}
                  aria-label="Delete weight entry"
                  className="rounded-lg p-1.5 text-alert-rose hover:bg-alert-rose-soft cursor-pointer"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            ))}
          </CardContent>
        </Card>
      </div>
    </AppShell>
  )
}
