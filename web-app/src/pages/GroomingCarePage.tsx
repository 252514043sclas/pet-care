import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Calendar, CheckCircle2, Circle, Plus, Scissors, Trash2 } from 'lucide-react'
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
import { getApiErrorMessage, groomingService } from '@/services'
import type { CareReminder, GroomingGuide, GroomingReminder } from '@/services/groomingService'
import { usePets } from '@/store/PetContext'

export function GroomingCarePage() {
  const { activePet } = usePets()
  const { showToast } = useToast()

  const [grooming, setGrooming] = useState<GroomingReminder[]>([])
  const [care, setCare] = useState<CareReminder[]>([])
  const [guides, setGuides] = useState<GroomingGuide[]>([])
  const [statusFilter, setStatusFilter] = useState<'all' | 'Scheduled' | 'Completed'>('all')

  const [groomModalOpen, setGroomModalOpen] = useState(false)
  const [activity, setActivity] = useState('Bath & Shampoo')
  const [remDate, setRemDate] = useState(() => new Date().toISOString().slice(0, 10))
  const [remTime, setRemTime] = useState('10:00 AM')
  const [careTitle, setCareTitle] = useState('')
  const [careTime, setCareTime] = useState('08:00 AM')
  const [careCategory, setCareCategory] = useState('Grooming')
  const [saving, setSaving] = useState(false)

  const loadData = useCallback(async () => {
    const guidesPromise = groomingService.getGroomingGuides().then(setGuides).catch(() => {})
    const carePromise = groomingService
      .listCareReminders()
      .then((list) => setCare(activePet ? list.filter((c) => c.pet_id === activePet.id) : list))
      .catch(() => {})
    const groomPromise = groomingService
      .listGroomingReminders(activePet ? { pet_id: activePet.id } : undefined)
      .then(setGrooming)
      .catch(() => {})
    await Promise.all([guidesPromise, carePromise, groomPromise])
  }, [activePet])

  useEffect(() => {
    void loadData()
  }, [loadData])

  const handleAddGrooming = async (e: FormEvent) => {
    e.preventDefault()
    if (!activePet) return
    setSaving(true)
    try {
      await groomingService.createGroomingReminder({
        pet_id: activePet.id,
        activity: activity.trim(),
        reminder_date: remDate,
        reminder_time: remTime,
        notification_enabled: true,
      })
      setGroomModalOpen(false)
      showToast({ title: 'Grooming reminder scheduled', variant: 'success' })
      await loadData()
    } catch (err) {
      showToast({ title: 'Save failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSaving(false)
    }
  }

  const handleToggleGroomingStatus = async (item: GroomingReminder) => {
    const next = item.status === 'Completed' ? 'Scheduled' : 'Completed'
    try {
      await groomingService.updateGroomingStatus(item.id, next)
      await loadData()
    } catch {
      showToast({ title: 'Could not update status', variant: 'error' })
    }
  }

  const handleDeleteGrooming = async (id: number) => {
    try {
      await groomingService.deleteGroomingReminder(id)
      await loadData()
      showToast({ title: 'Grooming reminder deleted', variant: 'info' })
    } catch {
      showToast({ title: 'Delete failed', variant: 'error' })
    }
  }

  const handleAddCare = async (e: FormEvent) => {
    e.preventDefault()
    if (!activePet || !careTitle.trim()) return
    try {
      await groomingService.createCareReminder({
        pet_id: activePet.id,
        title: careTitle.trim(),
        reminder_time: careTime,
        category: careCategory,
      })
      setCareTitle('')
      await loadData()
      showToast({ title: 'Care reminder added', variant: 'success' })
    } catch (err) {
      showToast({ title: 'Save failed', description: getApiErrorMessage(err), variant: 'error' })
    }
  }

  const handleToggleCare = async (id: number) => {
    try {
      await groomingService.toggleCareReminder(id)
      await loadData()
    } catch {
      showToast({ title: 'Toggle failed', variant: 'error' })
    }
  }

  const handleDeleteCare = async (id: number) => {
    try {
      await groomingService.deleteCareReminder(id)
      await loadData()
    } catch {
      showToast({ title: 'Delete failed', variant: 'error' })
    }
  }

  const visibleGrooming = grooming.filter((g) =>
    statusFilter === 'all' ? true : g.status === statusFilter,
  )

  return (
    <AppShell pageTitle="Grooming & Care">
      <div className="space-y-6">
        <div className="grid gap-6 lg:grid-cols-2">
          {/* Grooming Calendar Reminders */}
          <Card>
            <CardHeader>
              <div>
                <CardTitle>Grooming Calendar ({visibleGrooming.length})</CardTitle>
                <CardDescription>Bath, nail trimming, coat brushing &amp; ear care</CardDescription>
              </div>
              {activePet && (
                <Button size="sm" leftIcon={<Plus className="h-3.5 w-3.5" />} onClick={() => setGroomModalOpen(true)}>
                  Schedule
                </Button>
              )}
            </CardHeader>
            <CardContent className="space-y-3">
              <div className="flex gap-1.5">
                {(['all', 'Scheduled', 'Completed'] as const).map((st) => (
                  <button
                    key={st}
                    type="button"
                    onClick={() => setStatusFilter(st)}
                    className={[
                      'rounded-full px-3 py-1 text-xs font-semibold cursor-pointer',
                      statusFilter === st
                        ? 'bg-emerald-primary text-white'
                        : 'border border-border-subtle bg-soft-bg text-ink-secondary',
                    ].join(' ')}
                  >
                    {st === 'all' ? 'All' : st}
                  </button>
                ))}
              </div>

              {visibleGrooming.length === 0 ? (
                <p className="text-sm text-ink-muted">No grooming reminders found.</p>
              ) : (
                visibleGrooming.map((g) => (
                  <div
                    key={g.id}
                    className="flex items-center justify-between gap-2 rounded-xl border border-border-subtle bg-soft-bg p-3"
                  >
                    <div className="flex items-center gap-2.5">
                      <Calendar className="h-4 w-4 text-mint-sage shrink-0" />
                      <div>
                        <p className="text-sm font-semibold text-emerald-dark">{g.activity}</p>
                        <p className="text-xs text-ink-secondary">
                          {g.reminder_date} at {g.reminder_time}
                        </p>
                      </div>
                    </div>
                    <div className="flex items-center gap-1.5">
                      <Button
                        size="sm"
                        variant={g.status === 'Completed' ? 'secondary' : 'outline'}
                        onClick={() => void handleToggleGroomingStatus(g)}
                      >
                        {g.status}
                      </Button>
                      <button
                        type="button"
                        onClick={() => void handleDeleteGrooming(g.id)}
                        className="rounded-lg p-1.5 text-alert-rose hover:bg-alert-rose-soft cursor-pointer"
                        aria-label="Delete grooming reminder"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  </div>
                ))
              )}
            </CardContent>
          </Card>

          {/* Daily Care Reminders */}
          <Card>
            <CardHeader>
              <div>
                <CardTitle>Daily Care Checklist ({care.length})</CardTitle>
                <CardDescription>Routine care, hygiene &amp; feeding tasks</CardDescription>
              </div>
            </CardHeader>
            <CardContent className="space-y-4">
              {activePet && (
                <form onSubmit={handleAddCare} className="grid gap-2.5 sm:grid-cols-3 items-end">
                  <Input
                    label="Task"
                    placeholder="Brush coat"
                    value={careTitle}
                    onChange={(e) => setCareTitle(e.target.value)}
                    required
                  />
                  <Input label="Time" value={careTime} onChange={(e) => setCareTime(e.target.value)} required />
                  <Select
                    label="Category"
                    value={careCategory}
                    onChange={(e) => setCareCategory(e.target.value)}
                    options={[
                      { value: 'Grooming', label: 'Grooming' },
                      { value: 'Care', label: 'Care' },
                      { value: 'Nutrition', label: 'Nutrition' },
                    ]}
                  />
                  <div className="sm:col-span-3">
                    <Button type="submit" size="sm" variant="secondary" leftIcon={<Plus className="h-3.5 w-3.5" />}>
                      Add Care Task
                    </Button>
                  </div>
                </form>
              )}

              <div className="space-y-2">
                {care.length === 0 ? (
                  <p className="text-sm text-ink-muted">No daily care reminders yet.</p>
                ) : (
                  care.map((item) => (
                    <div
                      key={item.id}
                      className="flex items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-3 py-2.5"
                    >
                      <button
                        type="button"
                        onClick={() => void handleToggleCare(item.id)}
                        className="flex items-center gap-2.5 text-left cursor-pointer"
                      >
                        {item.is_completed ? (
                          <CheckCircle2 className="h-4 w-4 text-mint-sage" />
                        ) : (
                          <Circle className="h-4 w-4 text-ink-muted" />
                        )}
                        <div>
                          <p className={`text-sm font-semibold ${item.is_completed ? 'line-through text-ink-muted' : 'text-ink-primary'}`}>
                            {item.title}
                          </p>
                          <p className="text-xs text-ink-secondary">
                            {item.category} • {item.reminder_time}
                          </p>
                        </div>
                      </button>
                      <button
                        type="button"
                        onClick={() => void handleDeleteCare(item.id)}
                        className="rounded-lg p-1.5 text-alert-rose hover:bg-alert-rose-soft cursor-pointer"
                        aria-label="Delete care reminder"
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  ))
                )}
              </div>
            </CardContent>
          </Card>
        </div>

        {/* Grooming Guides */}
        <Card>
          <CardHeader>
            <div>
              <CardTitle>Grooming Guides &amp; Tutorials</CardTitle>
              <CardDescription>Step-by-step coat, nail &amp; hygiene routines</CardDescription>
            </div>
            <Scissors className="h-5 w-5 text-mint-sage" />
          </CardHeader>
          <CardContent className="grid gap-4 md:grid-cols-3">
            {guides.map((guide) => (
              <div key={guide.id} className="rounded-xl border border-border-subtle bg-soft-bg p-4 space-y-2">
                <div className="flex items-center justify-between gap-2">
                  <h3 className="text-sm font-bold text-emerald-dark">{guide.title}</h3>
                  <Badge variant="mint">{guide.category}</Badge>
                </div>
                <p className="whitespace-pre-line text-xs leading-relaxed text-ink-secondary">
                  {guide.steps}
                </p>
              </div>
            ))}
          </CardContent>
        </Card>
      </div>

      <Dialog
        open={groomModalOpen}
        onClose={() => setGroomModalOpen(false)}
        title="Schedule Grooming Reminder"
        footer={
          <>
            <Button variant="outline" size="sm" onClick={() => setGroomModalOpen(false)}>
              Cancel
            </Button>
            <Button size="sm" loading={saving} type="submit" form="groom-form">
              Save Reminder
            </Button>
          </>
        }
      >
        <form id="groom-form" onSubmit={handleAddGrooming} className="space-y-3">
          <Input label="Activity" value={activity} onChange={(e) => setActivity(e.target.value)} required requiredMark />
          <div className="grid gap-3 sm:grid-cols-2">
            <Input label="Date" type="date" value={remDate} onChange={(e) => setRemDate(e.target.value)} required requiredMark />
            <Input label="Time" value={remTime} onChange={(e) => setRemTime(e.target.value)} required requiredMark />
          </div>
        </form>
      </Dialog>
    </AppShell>
  )
}
