import { useEffect, useState, type ChangeEvent, type FormEvent } from 'react'
import { Camera, HeartPulse, PawPrint, Plus, Syringe, Trash2 } from 'lucide-react'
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
import { getApiErrorMessage, petService } from '@/services'
import { usePets } from '@/store/PetContext'
import { resolveAssetUrl, resizeImageToBase64 } from '@/utils/media'

export function PetProfilePage() {
  const { pets, activePet, selectPet, refreshPets } = usePets()
  const { showToast } = useToast()

  const [name, setName] = useState('')
  const [species, setSpecies] = useState('')
  const [breed, setBreed] = useState('')
  const [ageYears, setAgeYears] = useState('')
  const [weightKg, setWeightKg] = useState('')
  const [gender, setGender] = useState('Female')
  const [microchipId, setMicrochipId] = useState('')
  const [saving, setSaving] = useState(false)
  const [uploadingPhoto, setUploadingPhoto] = useState(false)
  const [deleteDialogOpen, setDeleteDialogOpen] = useState(false)

  useEffect(() => {
    if (!activePet) return
    setName(activePet.name)
    setSpecies(activePet.species)
    setBreed(activePet.breed)
    setAgeYears(activePet.age_years)
    setWeightKg(String(activePet.weight_kg))
    setGender(activePet.gender || 'Female')
    setMicrochipId(activePet.microchip_id ?? '')
  }, [activePet])

  const handleSave = async (e: FormEvent) => {
    e.preventDefault()
    if (!activePet) return
    setSaving(true)
    try {
      await petService.update(activePet.id, {
        name: name.trim(),
        species: species.trim(),
        breed: breed.trim(),
        age_years: ageYears.trim(),
        weight_kg: Number(weightKg) || 0,
        gender,
        microchip_id: microchipId.trim() || null,
      })
      await refreshPets()
      showToast({ title: 'Pet profile updated', variant: 'success' })
    } catch (err) {
      showToast({ title: 'Update failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSaving(false)
    }
  }

  const handlePhotoUpload = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    if (!file || !activePet) return
    setUploadingPhoto(true)
    try {
      const encoded = await resizeImageToBase64(file, 512, 0.85)
      await petService.uploadPhoto(activePet.id, encoded)
      await refreshPets()
      showToast({ title: 'Pet photo updated', variant: 'success' })
    } catch (err) {
      showToast({ title: 'Photo upload failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setUploadingPhoto(false)
    }
  }

  const handleDelete = async () => {
    if (!activePet) return
    try {
      await petService.remove(activePet.id)
      setDeleteDialogOpen(false)
      await refreshPets()
      showToast({ title: 'Pet deleted', variant: 'info' })
    } catch (err) {
      showToast({ title: 'Delete failed', description: getApiErrorMessage(err), variant: 'error' })
    }
  }

  const photoUrl = resolveAssetUrl(activePet?.image_url)

  return (
    <AppShell pageTitle="Pet Profile">
      <div className="space-y-6">
        {!activePet ? (
          <Card className="p-8 text-center">
            <p className="text-sm text-ink-secondary">No pets registered yet.</p>
            <Link to="/pets/new" className="mt-4 inline-block">
              <Button leftIcon={<Plus className="h-4 w-4" />}>Add Your First Pet</Button>
            </Link>
          </Card>
        ) : (
          <div className="grid gap-6 lg:grid-cols-3">
            {/* Left column: Photo + Switcher */}
            <div className="space-y-6">
              <Card className="p-5">
                <div className="flex flex-col items-center text-center space-y-3">
                  <div className="flex h-28 w-28 items-center justify-center overflow-hidden rounded-3xl border border-border-subtle bg-mint-soft text-emerald-primary">
                    {photoUrl ? (
                      <img src={photoUrl} alt={activePet.name} className="h-full w-full object-cover" />
                    ) : (
                      <PawPrint className="h-12 w-12" />
                    )}
                  </div>
                  <div>
                    <h2 className="text-lg font-bold text-emerald-dark">{activePet.name}</h2>
                    <p className="text-xs text-ink-secondary">
                      {activePet.species} • {activePet.breed}
                    </p>
                  </div>
                  <label className="inline-flex items-center gap-2 rounded-xl border border-border-subtle bg-soft-bg px-3 py-1.5 text-xs font-semibold text-emerald-dark hover:bg-mint-soft cursor-pointer">
                    <Camera className="h-3.5 w-3.5" />
                    <span>{uploadingPhoto ? 'Uploading...' : 'Change Photo'}</span>
                    <input
                      type="file"
                      accept="image/*"
                      onChange={(e) => void handlePhotoUpload(e)}
                      disabled={uploadingPhoto}
                      className="hidden"
                    />
                  </label>
                </div>

                <div className="mt-5 grid grid-cols-2 gap-2.5 border-t border-border-subtle pt-4 text-center">
                  <Link
                    to="/health"
                    className="rounded-xl bg-soft-bg p-2.5 hover:bg-mint-soft transition-colors"
                  >
                    <HeartPulse className="mx-auto h-4 w-4 text-mint-sage" />
                    <p className="mt-1 text-xs font-bold text-emerald-dark">
                      {activePet.health_score != null ? `${activePet.health_score}/100` : 'N/A'}
                    </p>
                    <p className="text-[11px] text-ink-muted">Health Score</p>
                  </Link>
                  <Link
                    to="/reminders/vaccinations"
                    className="rounded-xl bg-soft-bg p-2.5 hover:bg-mint-soft transition-colors"
                  >
                    <Syringe className="mx-auto h-4 w-4 text-emerald-primary" />
                    <p className="mt-1 text-xs font-bold text-emerald-dark truncate">
                      {activePet.vaccination_status || 'Unknown'}
                    </p>
                    <p className="text-[11px] text-ink-muted">Vaccines</p>
                  </Link>
                </div>
              </Card>

              <Card>
                <CardHeader>
                  <div>
                    <CardTitle>Switch Pet ({pets.length})</CardTitle>
                    <CardDescription>Select active pet profile</CardDescription>
                  </div>
                  <Link to="/pets/new">
                    <Button size="sm" variant="secondary" leftIcon={<Plus className="h-3.5 w-3.5" />}>
                      New
                    </Button>
                  </Link>
                </CardHeader>
                <CardContent className="space-y-2">
                  {pets.map((p) => (
                    <button
                      key={p.id}
                      type="button"
                      onClick={() => void selectPet(p.id)}
                      className={[
                        'flex w-full items-center justify-between rounded-xl border px-3 py-2 text-left text-xs transition-colors cursor-pointer',
                        p.id === activePet.id
                          ? 'border-mint-sage bg-mint-soft font-semibold text-emerald-dark'
                          : 'border-border-subtle bg-soft-bg text-ink-secondary hover:bg-mint-soft/40',
                      ].join(' ')}
                    >
                      <span>
                        {p.name} ({p.species})
                      </span>
                      {p.id === activePet.id && <Badge variant="emerald">Active</Badge>}
                    </button>
                  ))}
                </CardContent>
              </Card>
            </div>

            {/* Right column: Edit Form */}
            <Card className="lg:col-span-2">
              <CardHeader>
                <div>
                  <CardTitle>Edit {activePet.name}&apos;s Details</CardTitle>
                  <CardDescription>Synced with MySQL pets table (`PUT /api/pets/{activePet.id}`)</CardDescription>
                </div>
                <Button
                  variant="danger"
                  size="sm"
                  leftIcon={<Trash2 className="h-3.5 w-3.5" />}
                  onClick={() => setDeleteDialogOpen(true)}
                >
                  Delete Pet
                </Button>
              </CardHeader>
              <CardContent>
                <form onSubmit={handleSave} className="grid gap-4 sm:grid-cols-2">
                  <Input label="Pet Name" value={name} onChange={(e) => setName(e.target.value)} required requiredMark />
                  <Input label="Species" value={species} onChange={(e) => setSpecies(e.target.value)} required requiredMark />
                  <Input label="Breed" value={breed} onChange={(e) => setBreed(e.target.value)} required requiredMark />
                  <Input label="Age" value={ageYears} onChange={(e) => setAgeYears(e.target.value)} required requiredMark />
                  <Input
                    label="Weight (kg)"
                    type="number"
                    step="0.01"
                    value={weightKg}
                    onChange={(e) => setWeightKg(e.target.value)}
                    required
                    requiredMark
                  />
                  <Select
                    label="Gender"
                    value={gender}
                    onChange={(e) => setGender(e.target.value)}
                    options={[
                      { value: 'Female', label: 'Female' },
                      { value: 'Male', label: 'Male' },
                    ]}
                  />
                  <Input
                    label="Microchip ID"
                    value={microchipId}
                    onChange={(e) => setMicrochipId(e.target.value)}
                    placeholder="Optional"
                  />
                  <div className="sm:col-span-2 flex justify-end pt-2">
                    <Button type="submit" loading={saving}>
                      Save Changes
                    </Button>
                  </div>
                </form>
              </CardContent>
            </Card>
          </div>
        )}
      </div>

      <Dialog
        open={deleteDialogOpen}
        onClose={() => setDeleteDialogOpen(false)}
        title="Delete Pet Profile?"
        description={`This will permanently delete ${activePet?.name ?? 'this pet'} and all linked meals, weights, records, and reminders.`}
        footer={
          <>
            <Button variant="outline" size="sm" onClick={() => setDeleteDialogOpen(false)}>
              Cancel
            </Button>
            <Button variant="danger" size="sm" onClick={() => void handleDelete()}>
              Delete Permanently
            </Button>
          </>
        }
      >
        <p className="text-sm text-ink-secondary">Are you sure you want to proceed?</p>
      </Dialog>
    </AppShell>
  )
}
