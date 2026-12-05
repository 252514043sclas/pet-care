import { useEffect, useState, type ChangeEvent, type FormEvent } from 'react'
import {
  Bell,
  Camera,
  HelpCircle,
  KeyRound,
  LogOut,
  MessageSquareWarning,
  Palette,
  PawPrint,
  Shield,
  Trash2,
  User,
} from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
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
  TextArea,
  useToast,
} from '@/components/ui'
import { AppShell } from '@/layouts/AppShell'
import { authService, getApiErrorMessage, petService, preferenceService, supportService } from '@/services'
import { useAuth } from '@/store/AuthContext'
import { usePets } from '@/store/PetContext'
import { useTheme } from '@/store/ThemeContext'
import type { FontSize, ThemeMode } from '@/types/api'
import { resolveAssetUrl, resizeImageToBase64 } from '@/utils/media'

export function SettingsPage() {
  const { user, logout, refreshSession } = useAuth()
  const { pets, activePet, refreshPets } = usePets()
  const { theme, fontSize, setTheme, setFontSize } = useTheme()
  const { showToast } = useToast()
  const navigate = useNavigate()

  const [name, setName] = useState(user?.name ?? '')
  const [email, setEmail] = useState(user?.email ?? '')
  const [savingProfile, setSavingProfile] = useState(false)

  const [notifVax, setNotifVax] = useState(true)
  const [notifMed, setNotifMed] = useState(true)
  const [notifAppt, setNotifAppt] = useState(true)

  const [passOpen, setPassOpen] = useState(false)
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmNewPassword, setConfirmNewPassword] = useState('')
  const [savingPass, setSavingPass] = useState(false)

  const [reportOpen, setReportOpen] = useState(false)
  const [reportCategory, setReportCategory] = useState('Bug')
  const [reportSubject, setReportSubject] = useState('')
  const [reportDesc, setReportDesc] = useState('')
  const [submittingReport, setSubmittingReport] = useState(false)

  const [faqOpen, setFaqOpen] = useState(false)
  const [privacyOpen, setPrivacyOpen] = useState(false)

  useEffect(() => {
    setName(user?.name ?? '')
    setEmail(user?.email ?? '')
  }, [user])

  useEffect(() => {
    void preferenceService
      .get()
      .then((prefs) => {
        setNotifVax(Boolean(prefs.notif_vaccination))
        setNotifMed(Boolean(prefs.notif_medication))
        setNotifAppt(Boolean(prefs.notif_appointments))
      })
      .catch(() => {})
  }, [])

  const handleSaveProfile = async (e: FormEvent) => {
    e.preventDefault()
    setSavingProfile(true)
    try {
      await authService.updateProfile({ name: name.trim(), email: email.trim() })
      await refreshSession()
      showToast({ title: 'Profile updated', variant: 'success' })
    } catch (err) {
      showToast({ title: 'Update failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSavingProfile(false)
    }
  }

  const handleAvatarUpload = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    if (!file) return
    try {
      const encoded = await resizeImageToBase64(file, 320, 0.85)
      await authService.uploadAvatar(encoded)
      await refreshSession()
      showToast({ title: 'Avatar updated', variant: 'success' })
    } catch (err) {
      showToast({ title: 'Avatar upload failed', description: getApiErrorMessage(err), variant: 'error' })
    }
  }

  const handleChangePassword = async (e: FormEvent) => {
    e.preventDefault()
    if (newPassword.length < 6) {
      showToast({ title: 'New password must be at least 6 characters', variant: 'warning' })
      return
    }
    if (newPassword !== confirmNewPassword) {
      showToast({ title: 'New passwords do not match', variant: 'warning' })
      return
    }
    setSavingPass(true)
    try {
      await authService.changePassword({ current_password: currentPassword, new_password: newPassword })
      setPassOpen(false)
      setCurrentPassword('')
      setNewPassword('')
      setConfirmNewPassword('')
      showToast({ title: 'Password updated', variant: 'success' })
    } catch (err) {
      showToast({ title: 'Password change failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSavingPass(false)
    }
  }

  const togglePref = async (key: 'notif_vaccination' | 'notif_medication' | 'notif_appointments', value: boolean) => {
    if (key === 'notif_vaccination') setNotifVax(value)
    if (key === 'notif_medication') setNotifMed(value)
    if (key === 'notif_appointments') setNotifAppt(value)
    try {
      await preferenceService.update({ [key]: value })
      showToast({ title: 'Notification preference saved', variant: 'success' })
    } catch {
      showToast({ title: 'Could not save preference', variant: 'error' })
    }
  }

  const handleDeletePet = async (petId: number, petName: string) => {
    try {
      await petService.remove(petId)
      await refreshPets()
      showToast({ title: `${petName} removed`, variant: 'info' })
    } catch (err) {
      showToast({ title: 'Delete failed', description: getApiErrorMessage(err), variant: 'error' })
    }
  }

  const handleSubmitReport = async (e: FormEvent) => {
    e.preventDefault()
    setSubmittingReport(true)
    try {
      await supportService.submitReport({
        category: reportCategory,
        subject: reportSubject.trim(),
        description: reportDesc.trim(),
      })
      setReportOpen(false)
      setReportSubject('')
      setReportDesc('')
      showToast({ title: 'Support report submitted', variant: 'success' })
    } catch (err) {
      showToast({ title: 'Submit failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSubmittingReport(false)
    }
  }

  const handleLogout = async () => {
    await logout()
    navigate('/login', { replace: true })
  }

  const avatarUrl = resolveAssetUrl(user?.avatar_url)

  return (
    <AppShell pageTitle="Settings">
      <div className="space-y-6">
        {/* Account & Password */}
        <Card>
          <CardHeader>
            <div className="flex items-center gap-3">
              <div className="flex h-12 w-12 items-center justify-center overflow-hidden rounded-2xl bg-mint-soft text-emerald-primary">
                {avatarUrl ? (
                  <img src={avatarUrl} alt={user?.name ?? 'User'} className="h-full w-full object-cover" />
                ) : (
                  <User className="h-6 w-6" />
                )}
              </div>
              <div>
                <CardTitle>Account Profile</CardTitle>
                <CardDescription>User ID #{user?.id} • Synced across Android &amp; Web</CardDescription>
              </div>
            </div>
            <label className="inline-flex items-center gap-1.5 rounded-xl border border-border-subtle bg-soft-bg px-3 py-1.5 text-xs font-semibold text-emerald-dark hover:bg-mint-soft cursor-pointer">
              <Camera className="h-3.5 w-3.5" />
              <span>Avatar</span>
              <input type="file" accept="image/*" onChange={(e) => void handleAvatarUpload(e)} className="hidden" />
            </label>
          </CardHeader>
          <CardContent className="space-y-4">
            <form onSubmit={handleSaveProfile} className="grid gap-3 sm:grid-cols-2 items-end">
              <Input label="Full Name" value={name} onChange={(e) => setName(e.target.value)} required />
              <Input label="Email Address" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
              <div className="sm:col-span-2 flex flex-wrap justify-between gap-2 pt-1">
                <Button type="button" variant="outline" size="sm" leftIcon={<KeyRound className="h-3.5 w-3.5" />} onClick={() => setPassOpen(true)}>
                  Change Password
                </Button>
                <Button type="submit" size="sm" loading={savingProfile}>
                  Save Profile
                </Button>
              </div>
            </form>
          </CardContent>
        </Card>

        {/* Manage Pets */}
        <Card>
          <CardHeader>
            <div>
              <CardTitle>Pet Profiles ({pets.length})</CardTitle>
              <CardDescription>All pets belonging to your account</CardDescription>
            </div>
            <Link to="/pets/new">
              <Button size="sm" leftIcon={<PawPrint className="h-3.5 w-3.5" />}>
                Add Pet
              </Button>
            </Link>
          </CardHeader>
          <CardContent className="space-y-2.5">
            {pets.map((p) => (
              <div key={p.id} className="flex items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2.5">
                <div className="flex items-center gap-2">
                  <span className="text-sm font-bold text-emerald-dark">{p.name}</span>
                  <span className="text-xs text-ink-secondary">
                    ({p.species} • {p.breed})
                  </span>
                  {activePet?.id === p.id && <Badge variant="emerald">Active</Badge>}
                </div>
                <button
                  type="button"
                  onClick={() => void handleDeletePet(p.id, p.name)}
                  aria-label={`Delete ${p.name}`}
                  className="rounded-lg p-1.5 text-alert-rose hover:bg-alert-rose-soft cursor-pointer"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            ))}
          </CardContent>
        </Card>

        {/* Notification Switches + Appearance */}
        <div className="grid gap-6 md:grid-cols-2">
          <Card>
            <CardHeader>
              <div>
                <CardTitle>Reminder Preferences</CardTitle>
                <CardDescription>Saved directly in MySQL (`user_preferences` &amp; `reminder_preferences`)</CardDescription>
              </div>
              <Bell className="h-5 w-5 text-mint-sage" />
            </CardHeader>
            <CardContent className="space-y-3 text-sm">
              <label className="flex items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2.5 cursor-pointer">
                <span>Vaccination Reminders</span>
                <input
                  type="checkbox"
                  checked={notifVax}
                  onChange={(e) => void togglePref('notif_vaccination', e.target.checked)}
                />
              </label>
              <label className="flex items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2.5 cursor-pointer">
                <span>Medication Reminders</span>
                <input
                  type="checkbox"
                  checked={notifMed}
                  onChange={(e) => void togglePref('notif_medication', e.target.checked)}
                />
              </label>
              <label className="flex items-center justify-between rounded-xl border border-border-subtle bg-soft-bg px-3.5 py-2.5 cursor-pointer">
                <span>Appointment Reminders</span>
                <input
                  type="checkbox"
                  checked={notifAppt}
                  onChange={(e) => void togglePref('notif_appointments', e.target.checked)}
                />
              </label>
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <div>
                <CardTitle>Appearance</CardTitle>
                <CardDescription>Synchronized theme mode &amp; typography scale</CardDescription>
              </div>
              <Palette className="h-5 w-5 text-mint-sage" />
            </CardHeader>
            <CardContent className="space-y-3">
              <Select
                label="Theme Mode"
                value={theme}
                onChange={(e) => void setTheme(e.target.value as ThemeMode)}
                options={[
                  { value: 'system', label: 'System Default' },
                  { value: 'light', label: 'Light' },
                  { value: 'dark', label: 'Dark' },
                ]}
              />
              <Select
                label="Font Size"
                value={fontSize}
                onChange={(e) => void setFontSize(e.target.value as FontSize)}
                options={[
                  { value: 'small', label: 'Small' },
                  { value: 'normal', label: 'Default' },
                  { value: 'large', label: 'Large' },
                ]}
              />
            </CardContent>
          </Card>
        </div>

        {/* Help, Privacy & Logout */}
        <Card className="p-5 flex flex-wrap items-center justify-between gap-3">
          <div className="flex flex-wrap gap-2">
            <Button variant="outline" size="sm" leftIcon={<HelpCircle className="h-3.5 w-3.5" />} onClick={() => setFaqOpen(true)}>
              Pet Care FAQs
            </Button>
            <Button variant="outline" size="sm" leftIcon={<Shield className="h-3.5 w-3.5" />} onClick={() => setPrivacyOpen(true)}>
              Privacy Policy
            </Button>
            <Button variant="outline" size="sm" leftIcon={<MessageSquareWarning className="h-3.5 w-3.5" />} onClick={() => setReportOpen(true)}>
              Report a Problem
            </Button>
          </div>
          <Button variant="danger" size="sm" leftIcon={<LogOut className="h-3.5 w-3.5" />} onClick={() => void handleLogout()}>
            Sign Out
          </Button>
        </Card>
      </div>

      {/* Change Password Dialog */}
      <Dialog
        open={passOpen}
        onClose={() => setPassOpen(false)}
        title="Change Password"
        footer={
          <>
            <Button variant="outline" size="sm" onClick={() => setPassOpen(false)}>Cancel</Button>
            <Button size="sm" loading={savingPass} type="submit" form="pass-form">Update Password</Button>
          </>
        }
      >
        <form id="pass-form" onSubmit={handleChangePassword} className="space-y-3">
          <Input label="Current Password" type="password" value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} required />
          <Input label="New Password (min 6 chars)" type="password" value={newPassword} onChange={(e) => setNewPassword(e.target.value)} required />
          <Input label="Confirm New Password" type="password" value={confirmNewPassword} onChange={(e) => setConfirmNewPassword(e.target.value)} required />
        </form>
      </Dialog>

      {/* Support Report Dialog */}
      <Dialog
        open={reportOpen}
        onClose={() => setReportOpen(false)}
        title="Report a Problem"
        footer={
          <>
            <Button variant="outline" size="sm" onClick={() => setReportOpen(false)}>Cancel</Button>
            <Button size="sm" loading={submittingReport} type="submit" form="report-form">Submit Report</Button>
          </>
        }
      >
        <form id="report-form" onSubmit={handleSubmitReport} className="space-y-3">
          <Select
            label="Category"
            value={reportCategory}
            onChange={(e) => setReportCategory(e.target.value)}
            options={[
              { value: 'Bug', label: 'Bug' },
              { value: 'AI Assistant', label: 'AI Assistant' },
              { value: 'Reminders', label: 'Reminders' },
              { value: 'General', label: 'General' },
            ]}
          />
          <Input label="Subject" value={reportSubject} onChange={(e) => setReportSubject(e.target.value)} required />
          <TextArea label="Description" value={reportDesc} onChange={(e) => setReportDesc(e.target.value)} placeholder="Describe the issue..." required />
        </form>
      </Dialog>

      <Dialog open={faqOpen} onClose={() => setFaqOpen(false)} title="Pet Care FAQs" footer={<Button size="sm" onClick={() => setFaqOpen(false)}>Close</Button>}>
        <div className="space-y-3 text-xs text-ink-secondary leading-relaxed">
          <p><strong className="text-emerald-dark">How is Health Score calculated?</strong><br />It combines logged medical checkups, AI visual/symptom scans, recent weight tracking, and active vaccination status.</p>
          <p><strong className="text-emerald-dark">Does AI Vision replace a veterinarian?</strong><br />No. Qwen3-VL offers preliminary visual guidance and red-flag triage only—always consult a veterinarian for medical diagnoses.</p>
        </div>
      </Dialog>

      <Dialog open={privacyOpen} onClose={() => setPrivacyOpen(false)} title="Privacy Policy" footer={<Button size="sm" onClick={() => setPrivacyOpen(false)}>Got It</Button>}>
        <p className="text-xs text-ink-secondary leading-relaxed">
          Your account credentials, pet profiles, health records, feeding logs, reminders, and AI chat history are stored strictly per authenticated account in the local MySQL database and processed via the local Ollama service.
        </p>
      </Dialog>
    </AppShell>
  )
}
