import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { CalendarClock, Edit2, Plus, Trash2 } from 'lucide-react'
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
import type { AppointmentItem } from '@/services/reminderService'
import { usePets } from '@/store/PetContext'

export function AppointmentsPage() {
  const { pets, activePet } = usePets()
  const { showToast } = useToast()

  const [items, setItems] = useState<AppointmentItem[]>([])
  const [dialogOpen, setDialogOpen] = useState(false)
  const [editing, setEditing] = useState<AppointmentItem | null>(null)
  const [petId, setPetId] = useState('')
  const [appointmentType, setAppointmentType] = useState('Veterinary Checkup')
  const [title, setTitle] = useState('')
  const [clinicOrVet, setClinicOrVet] = useState('')
  const [clinicAddress, setClinicAddress] = useState('')
  const [appointmentDate, setAppointmentDate] = useState(() => new Date().toISOString().slice(0, 10))
  const [appointmentTime, setAppointmentTime] = useState('10:30 AM')
  const [remindBefore, setRemindBefore] = useState('60')
  const [notifEnabled, setNotifEnabled] = useState(true)
  const [saving, setSaving] = useState(false)

  const loadList = useCallback(async () => {
    try {
      const list = await reminderService.listAppointments()
      setItems(list)
    } catch {
      showToast({ title: 'Failed to load appointments', variant: 'error' })
    }
  }, [showToast])

  useEffect(() => {
    void loadList()
  }, [loadList])

  const openAdd = () => {
    setEditing(null)
    setPetId(String(activePet?.id ?? pets[0]?.id ?? ''))
    setAppointmentType('Veterinary Checkup')
    setTitle('')
    setClinicOrVet('')
    setClinicAddress('')
    setAppointmentDate(new Date().toISOString().slice(0, 10))
    setAppointmentTime('10:30 AM')
    setRemindBefore('60')
    setNotifEnabled(true)
    setDialogOpen(true)
  }

  const openEdit = (item: AppointmentItem) => {
    setEditing(item)
    setPetId(String(item.pet_id))
    setAppointmentType(item.appointment_type)
    setTitle(item.title)
    setClinicOrVet(item.clinic_or_vet ?? '')
    setClinicAddress(item.clinic_address ?? '')
    setAppointmentDate(item.appointment_date)
    setAppointmentTime(item.appointment_time)
    setRemindBefore(String(item.remind_before_minutes ?? 60))
    setNotifEnabled(Boolean(item.notification_enabled))
    setDialogOpen(true)
  }

  const handleSave = async (e: FormEvent) => {
    e.preventDefault()
    if (!petId || !title.trim()) return
    setSaving(true)
    try {
      const payload = {
        pet_id: Number(petId),
        appointment_type: appointmentType,
        title: title.trim(),
        clinic_or_vet: clinicOrVet.trim() || null,
        clinic_address: clinicAddress.trim() || null,
        appointment_date: appointmentDate,
        appointment_time: appointmentTime,
        remind_before_minutes: Number(remindBefore) || 60,
        notification_enabled: notifEnabled,
      }
      if (editing) {
        await reminderService.updateAppointment(editing.id, payload)
        showToast({ title: 'Appointment updated', variant: 'success' })
      } else {
        await reminderService.createAppointment(payload)
        showToast({ title: 'Appointment scheduled', variant: 'success' })
      }
      setDialogOpen(false)
      await loadList()
    } catch (err) {
      showToast({ title: 'Save failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSaving(false)
    }
  }

  const handleStatusChange = async (id: number, status: string) => {
    try {
      await reminderService.updateAppointmentStatus(id, status)
      await loadList()
    } catch {
      showToast({ title: 'Status update failed', variant: 'error' })
    }
  }

  const handleDelete = async (id: number) => {
    try {
      await reminderService.deleteAppointment(id)
      await loadList()
      showToast({ title: 'Appointment deleted', variant: 'info' })
    } catch {
      showToast({ title: 'Delete failed', variant: 'error' })
    }
  }

  return (
    <AppShell pageTitle="Appointment Reminders">
      <div className="space-y-6">
        <Card>
          <CardHeader>
            <div>
              <CardTitle>Veterinary &amp; Grooming Appointments ({items.length})</CardTitle>
              <CardDescription>Clinic bookings, vet details &amp; lead-time alerts</CardDescription>
            </div>
            <Button size="sm" leftIcon={<Plus className="h-3.5 w-3.5" />} onClick={openAdd} disabled={pets.length === 0}>
              Book Appointment
            </Button>
          </CardHeader>
          <CardContent className="space-y-3">
            {items.length === 0 ? (
              <p className="text-sm text-ink-muted">No appointments scheduled.</p>
            ) : (
              items.map((a) => (
                <div
                  key={a.id}
                  className="flex flex-col gap-3 rounded-xl border border-border-subtle bg-soft-bg p-4 sm:flex-row sm:items-center sm:justify-between"
                >
                  <div className="flex items-start gap-3">
                    <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-sky-soft text-sky-blue">
                      <CalendarClock className="h-5 w-5" />
                    </div>
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="text-sm font-bold text-emerald-dark">{a.title}</span>
                        {a.pet_name && <Badge variant="neutral">{a.pet_name}</Badge>}
                        <Badge variant={a.status === 'Completed' ? 'emerald' : a.status === 'Cancelled' ? 'rose' : 'sky'}>
                          {a.status}
                        </Badge>
                      </div>
                      <p className="mt-1 text-xs text-ink-secondary">
                        {a.appointment_type} • {a.appointment_date} at {a.appointment_time}
                        {a.clinic_or_vet ? ` • ${a.clinic_or_vet}` : ''}
                      </p>
                      {a.clinic_address && <p className="text-[11px] text-ink-muted">{a.clinic_address}</p>}
                    </div>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    {a.status === 'Scheduled' && (
                      <Button size="sm" variant="secondary" onClick={() => void handleStatusChange(a.id, 'Completed')}>
                        Complete
                      </Button>
                    )}
                    <Button size="sm" variant="outline" onClick={() => openEdit(a)} leftIcon={<Edit2 className="h-3.5 w-3.5" />}>
                      Edit
                    </Button>
                    <Button size="sm" variant="danger" onClick={() => void handleDelete(a.id)} leftIcon={<Trash2 className="h-3.5 w-3.5" />}>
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
        title={editing ? 'Edit Appointment' : 'Schedule Appointment'}
        footer={
          <>
            <Button variant="outline" size="sm" onClick={() => setDialogOpen(false)}>
              Cancel
            </Button>
            <Button size="sm" loading={saving} type="submit" form="appt-form">
              Save
            </Button>
          </>
        }
      >
        <form id="appt-form" onSubmit={handleSave} className="space-y-3">
          <Select
            label="Select Pet"
            value={petId}
            onChange={(e) => setPetId(e.target.value)}
            options={pets.map((p) => ({ value: String(p.id), label: `${p.name} (${p.species})` }))}
          />
          <div className="grid gap-3 sm:grid-cols-2">
            <Select
              label="Type"
              value={appointmentType}
              onChange={(e) => setAppointmentType(e.target.value)}
              options={[
                { value: 'Veterinary Checkup', label: 'Veterinary Checkup' },
                { value: 'Vaccination Visit', label: 'Vaccination Visit' },
                { value: 'Grooming Appointment', label: 'Grooming Appointment' },
                { value: 'Dental Care', label: 'Dental Care' },
              ]}
            />
            <Input label="Title" value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Annual Wellness Exam" required requiredMark />
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Input label="Date" type="date" value={appointmentDate} onChange={(e) => setAppointmentDate(e.target.value)} required />
            <Input label="Time" value={appointmentTime} onChange={(e) => setAppointmentTime(e.target.value)} required />
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Input label="Clinic / Vet Name" value={clinicOrVet} onChange={(e) => setClinicOrVet(e.target.value)} placeholder="Green Paws Clinic" />
            <Select
              label="Remind Before"
              value={remindBefore}
              onChange={(e) => setRemindBefore(e.target.value)}
              options={[
                { value: '15', label: '15 minutes' },
                { value: '30', label: '30 minutes' },
                { value: '60', label: '1 hour' },
                { value: '1440', label: '1 day' },
              ]}
            />
          </div>
          <Input label="Clinic Address (Optional)" value={clinicAddress} onChange={(e) => setClinicAddress(e.target.value)} />
          <label className="flex items-center gap-2 text-xs font-medium text-ink-primary cursor-pointer">
            <input type="checkbox" checked={notifEnabled} onChange={(e) => setNotifEnabled(e.target.checked)} />
            Enable Reminder Alert
          </label>
        </form>
      </Dialog>
    </AppShell>
  )
}
