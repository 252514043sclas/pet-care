import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { Edit2, Pill, Plus, Trash2 } from 'lucide-react'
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
import type { MedicationItem } from '@/services/reminderService'
import { usePets } from '@/store/PetContext'

export function MedicationsPage() {
  const { pets, activePet } = usePets()
  const { showToast } = useToast()

  const [items, setItems] = useState<MedicationItem[]>([])
  const [dialogOpen, setDialogOpen] = useState(false)
  const [editing, setEditing] = useState<MedicationItem | null>(null)
  const [petId, setPetId] = useState('')
  const [medicineName, setMedicineName] = useState('')
  const [dosage, setDosage] = useState('1 tablet')
  const [frequency, setFrequency] = useState('Once Daily')
  const [scheduledTime, setScheduledTime] = useState('09:00 AM')
  const [additionalTimes, setAdditionalTimes] = useState('')
  const [startDate, setStartDate] = useState(() => new Date().toISOString().slice(0, 10))
  const [endDate, setEndDate] = useState('')
  const [notifEnabled, setNotifEnabled] = useState(true)
  const [saving, setSaving] = useState(false)

  const loadList = useCallback(async () => {
    try {
      const list = await reminderService.listMedications()
      setItems(list)
    } catch {
      showToast({ title: 'Failed to load medications', variant: 'error' })
    }
  }, [showToast])

  useEffect(() => {
    void loadList()
  }, [loadList])

  const openAdd = () => {
    setEditing(null)
    setPetId(String(activePet?.id ?? pets[0]?.id ?? ''))
    setMedicineName('')
    setDosage('1 tablet')
    setFrequency('Once Daily')
    setScheduledTime('09:00 AM')
    setAdditionalTimes('')
    setStartDate(new Date().toISOString().slice(0, 10))
    setEndDate('')
    setNotifEnabled(true)
    setDialogOpen(true)
  }

  const openEdit = (item: MedicationItem) => {
    setEditing(item)
    setPetId(String(item.pet_id))
    setMedicineName(item.medicine_name)
    setDosage(item.dosage)
    setFrequency(item.frequency)
    setScheduledTime(item.scheduled_time)
    setAdditionalTimes(item.additional_times ?? '')
    setStartDate(item.start_date)
    setEndDate(item.end_date ?? '')
    setNotifEnabled(Boolean(item.notification_enabled))
    setDialogOpen(true)
  }

  const handleSave = async (e: FormEvent) => {
    e.preventDefault()
    if (!petId || !medicineName.trim()) return
    setSaving(true)
    try {
      const payload = {
        pet_id: Number(petId),
        medicine_name: medicineName.trim(),
        dosage: dosage.trim() || '1 dose',
        frequency,
        scheduled_time: scheduledTime.trim(),
        additional_times: additionalTimes.trim() || null,
        start_date: startDate,
        end_date: endDate || null,
        notification_enabled: notifEnabled,
      }
      if (editing) {
        await reminderService.updateMedication(editing.id, payload)
        showToast({ title: 'Medication schedule updated', variant: 'success' })
      } else {
        await reminderService.createMedication(Number(petId), payload)
        showToast({ title: 'Medication schedule saved', variant: 'success' })
      }
      setDialogOpen(false)
      await loadList()
    } catch (err) {
      showToast({ title: 'Save failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSaving(false)
    }
  }

  const handleToggleStatus = async (item: MedicationItem) => {
    const next = item.status === 'Completed' ? 'Active' : 'Completed'
    try {
      await reminderService.updateMedicationStatus(item.id, next)
      await loadList()
    } catch {
      showToast({ title: 'Failed to update status', variant: 'error' })
    }
  }

  const handleDelete = async (id: number) => {
    try {
      await reminderService.deleteMedication(id)
      await loadList()
      showToast({ title: 'Medication deleted', variant: 'info' })
    } catch {
      showToast({ title: 'Delete failed', variant: 'error' })
    }
  }

  return (
    <AppShell pageTitle="Medication Reminders">
      <div className="space-y-6">
        <Card>
          <CardHeader>
            <div>
              <CardTitle>Multi-Pet Medication Schedules ({items.length})</CardTitle>
              <CardDescription>Daily, twice-daily &amp; custom prescription alerts</CardDescription>
            </div>
            <Button size="sm" leftIcon={<Plus className="h-3.5 w-3.5" />} onClick={openAdd} disabled={pets.length === 0}>
              Add Medication
            </Button>
          </CardHeader>
          <CardContent className="space-y-3">
            {items.length === 0 ? (
              <p className="text-sm text-ink-muted">No medication reminders saved yet.</p>
            ) : (
              items.map((m) => (
                <div
                  key={m.id}
                  className="flex flex-col gap-3 rounded-xl border border-border-subtle bg-soft-bg p-4 sm:flex-row sm:items-center sm:justify-between"
                >
                  <div className="flex items-start gap-3">
                    <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-alert-rose-soft text-alert-rose">
                      <Pill className="h-5 w-5" />
                    </div>
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="text-sm font-bold text-emerald-dark">{m.medicine_name}</span>
                        {m.pet_name && <Badge variant="neutral">{m.pet_name}</Badge>}
                        <Badge variant={m.status === 'Active' ? 'emerald' : 'neutral'}>{m.status}</Badge>
                      </div>
                      <p className="mt-1 text-xs text-ink-secondary">
                        Dosage: {m.dosage} • {m.frequency} • {m.scheduled_time}
                        {m.additional_times ? `, ${m.additional_times}` : ''} • Start: {m.start_date}
                      </p>
                    </div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <Button size="sm" variant="secondary" onClick={() => void handleToggleStatus(m)}>
                      {m.status === 'Active' ? 'Mark Completed' : 'Reactivate'}
                    </Button>
                    <Button size="sm" variant="outline" onClick={() => openEdit(m)} leftIcon={<Edit2 className="h-3.5 w-3.5" />}>
                      Edit
                    </Button>
                    <Button size="sm" variant="danger" onClick={() => void handleDelete(m.id)} leftIcon={<Trash2 className="h-3.5 w-3.5" />}>
                      Delete
                    </Button>
                  </div>
                </div>
              ))
            )}
          </CardContent>
        </Card>
      </div>

      <Dialog
        open={dialogOpen}
        onClose={() => setDialogOpen(false)}
        title={editing ? 'Edit Medication' : 'New Medication Schedule'}
        footer={
          <>
            <Button variant="outline" size="sm" onClick={() => setDialogOpen(false)}>
              Cancel
            </Button>
            <Button size="sm" loading={saving} type="submit" form="med-form">
              Save
            </Button>
          </>
        }
      >
        <form id="med-form" onSubmit={handleSave} className="space-y-3">
          <Select
            label="Select Pet"
            value={petId}
            onChange={(e) => setPetId(e.target.value)}
            options={pets.map((p) => ({ value: String(p.id), label: `${p.name} (${p.species})` }))}
          />
          <div className="grid gap-3 sm:grid-cols-2">
            <Input label="Medicine Name" value={medicineName} onChange={(e) => setMedicineName(e.target.value)} required requiredMark />
            <Input label="Dosage" value={dosage} onChange={(e) => setDosage(e.target.value)} required requiredMark />
            <Select
              label="Frequency"
              value={frequency}
              onChange={(e) => setFrequency(e.target.value)}
              options={[
                { value: 'Once Daily', label: 'Once Daily' },
                { value: 'Twice Daily', label: 'Twice Daily' },
                { value: 'Custom', label: 'Custom' },
              ]}
            />
            <Input label="Primary Time" value={scheduledTime} onChange={(e) => setScheduledTime(e.target.value)} required />
          </div>
          {frequency !== 'Once Daily' && (
            <Input
              label="Additional Dose Times"
              value={additionalTimes}
              onChange={(e) => setAdditionalTimes(e.target.value)}
              placeholder="e.g. 09:00 PM"
            />
          )}
          <div className="grid gap-3 sm:grid-cols-2">
            <Input label="Start Date" type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} required />
            <Input label="End Date (Optional)" type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} />
          </div>
          <label className="flex items-center gap-2 text-xs font-medium text-ink-primary cursor-pointer">
            <input type="checkbox" checked={notifEnabled} onChange={(e) => setNotifEnabled(e.target.checked)} />
            Enable Dose Reminder
          </label>
        </form>
      </Dialog>
    </AppShell>
  )
}
