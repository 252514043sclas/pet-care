import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Edit2, Plus, Syringe, Trash2 } from 'lucide-react'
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
import { getApiErrorMessage, reminderService } from '@/services'
import type { VaccinationItem } from '@/services/reminderService'
import { usePets } from '@/store/PetContext'

export function VaccinationsPage() {
  const { pets, activePet } = usePets()
  const { showToast } = useToast()

  const [items, setItems] = useState<VaccinationItem[]>([])
  const [dialogOpen, setDialogOpen] = useState(false)
  const [editing, setEditing] = useState<VaccinationItem | null>(null)
  const [petId, setPetId] = useState('')
  const [vaccineName, setVaccineName] = useState('')
  const [vaccinationDate, setVaccinationDate] = useState(() => new Date().toISOString().slice(0, 10))
  const [nextDueDate, setNextDueDate] = useState(() => new Date().toISOString().slice(0, 10))
  const [reminderDate, setReminderDate] = useState(() => new Date().toISOString().slice(0, 10))
  const [reminderTime, setReminderTime] = useState('09:00 AM')
  const [notifEnabled, setNotifEnabled] = useState(true)
  const [saving, setSaving] = useState(false)

  const loadList = useCallback(async () => {
    try {
      const list = await reminderService.listVaccinations()
      setItems(list)
    } catch {
      showToast({ title: 'Failed to load vaccinations', variant: 'error' })
    }
  }, [showToast])

  useEffect(() => {
    void loadList()
  }, [loadList])

  const openAdd = () => {
    setEditing(null)
    setPetId(String(activePet?.id ?? pets[0]?.id ?? ''))
    setVaccineName('')
    const today = new Date().toISOString().slice(0, 10)
    setVaccinationDate(today)
    setNextDueDate(today)
    setReminderDate(today)
    setReminderTime('09:00 AM')
    setNotifEnabled(true)
    setDialogOpen(true)
  }

  const openEdit = (item: VaccinationItem) => {
    setEditing(item)
    setPetId(String(item.pet_id))
    setVaccineName(item.vaccine_name)
    setVaccinationDate(item.vaccination_date)
    setNextDueDate(item.next_due_date)
    setReminderDate(item.reminder_date ?? item.next_due_date)
    setReminderTime(item.reminder_time ?? '09:00 AM')
    setNotifEnabled(Boolean(item.notification_enabled))
    setDialogOpen(true)
  }

  const handleSave = async (e: FormEvent) => {
    e.preventDefault()
    if (!petId || !vaccineName.trim()) return
    setSaving(true)
    try {
      const payload = {
        pet_id: Number(petId),
        vaccine_name: vaccineName.trim(),
        vaccination_date: vaccinationDate,
        next_due_date: nextDueDate,
        reminder_date: reminderDate || nextDueDate,
        reminder_time: reminderTime,
        notification_enabled: notifEnabled,
      }
      if (editing) {
        await reminderService.updateVaccination(editing.vaccine_id ?? editing.id ?? 0, payload)
        showToast({ title: 'Vaccination reminder updated', variant: 'success' })
      } else {
        await reminderService.createVaccination(payload)
        showToast({ title: 'Vaccination reminder added', variant: 'success' })
      }
      setDialogOpen(false)
      await loadList()
    } catch (err) {
      showToast({ title: 'Save failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSaving(false)
    }
  }

  const handleDelete = async (id: number) => {
    try {
      await reminderService.deleteVaccination(id)
      await loadList()
      showToast({ title: 'Vaccination deleted', variant: 'info' })
    } catch {
      showToast({ title: 'Delete failed', variant: 'error' })
    }
  }

  return (
    <AppShell pageTitle="Vaccination Reminders">
      <div className="space-y-6">
        <Card>
          <CardHeader>
            <div>
              <CardTitle>Multi-Pet Vaccination Reminders ({items.length})</CardTitle>
              <CardDescription>Track shot dates, booster due dates &amp; reminder alerts</CardDescription>
            </div>
            <Button size="sm" leftIcon={<Plus className="h-3.5 w-3.5" />} onClick={openAdd} disabled={pets.length === 0}>
              Add Vaccination
            </Button>
          </CardHeader>
          <CardContent className="space-y-3">
            {items.length === 0 ? (
              <p className="text-sm text-ink-muted">No vaccination reminders saved yet.</p>
            ) : (
              items.map((v) => {
                const vacId = v.vaccine_id ?? v.id ?? 0
                return (
                <div
                  key={vacId}
                  className="flex flex-col gap-3 rounded-xl border border-border-subtle bg-soft-bg p-4 sm:flex-row sm:items-center sm:justify-between"
                >
                  <div className="flex items-start gap-3">
                    <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-mint-soft text-emerald-primary">
                      <Syringe className="h-5 w-5" />
                    </div>
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="text-sm font-bold text-emerald-dark">{v.vaccine_name}</span>
                        {v.pet_name && <Badge variant="neutral">{v.pet_name}</Badge>}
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
                      <p className="mt-1 text-xs text-ink-secondary">
                        Given: {v.vaccination_date} • Next Due: {v.next_due_date} • Alert: {v.reminder_date ?? v.next_due_date} {v.reminder_time}
                      </p>
                    </div>
                  </div>
                  <div className="flex items-center gap-2">
                    <Button size="sm" variant="outline" onClick={() => openEdit(v)} leftIcon={<Edit2 className="h-3.5 w-3.5" />}>
                      Edit
                    </Button>
                    <Button size="sm" variant="danger" onClick={() => void handleDelete(vacId)} leftIcon={<Trash2 className="h-3.5 w-3.5" />}>
                      Delete
                    </Button>
                  </div>
                </div>
                )
              })
            )}
          </CardContent>
        </Card>
      </div>

      <Dialog
        open={dialogOpen}
        onClose={() => setDialogOpen(false)}
        title={editing ? 'Edit Vaccination Reminder' : 'New Vaccination Reminder'}
        footer={
          <>
            <Button variant="outline" size="sm" onClick={() => setDialogOpen(false)}>
              Cancel
            </Button>
            <Button size="sm" loading={saving} type="submit" form="vax-form">
              Save
            </Button>
          </>
        }
      >
        <form id="vax-form" onSubmit={handleSave} className="space-y-3">
          <Select
            label="Select Pet"
            value={petId}
            onChange={(e) => setPetId(e.target.value)}
            options={pets.map((p) => ({ value: String(p.id), label: `${p.name} (${p.species})` }))}
          />
          <Input label="Vaccine Name" value={vaccineName} onChange={(e) => setVaccineName(e.target.value)} placeholder="Rabies Booster" required requiredMark />
          <div className="grid gap-3 sm:grid-cols-2">
            <Input label="Vaccination Date" type="date" value={vaccinationDate} onChange={(e) => setVaccinationDate(e.target.value)} required />
            <Input label="Next Due Date" type="date" value={nextDueDate} onChange={(e) => setNextDueDate(e.target.value)} required />
            <Input label="Reminder Date" type="date" value={reminderDate} onChange={(e) => setReminderDate(e.target.value)} />
            <Input label="Reminder Time" value={reminderTime} onChange={(e) => setReminderTime(e.target.value)} />
          </div>
          <label className="flex items-center gap-2 text-xs font-medium text-ink-primary cursor-pointer">
            <input type="checkbox" checked={notifEnabled} onChange={(e) => setNotifEnabled(e.target.checked)} />
            Enable Reminder Alert
          </label>
        </form>
      </Dialog>
    </AppShell>
  )
}
