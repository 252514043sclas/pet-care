import { useState, type ChangeEvent, type FormEvent } from 'react'
import { ArrowLeft, Camera, PawPrint } from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import { Button, Card, CardContent, CardDescription, CardHeader, CardTitle, Input, Select, useToast } from '@/components/ui'
import { AuthLayout } from '@/layouts/AuthLayout'
import { getApiErrorMessage, petService } from '@/services'
import { usePets } from '@/store/PetContext'
import { resizeImageToBase64 } from '@/utils/media'

const SPECIES_LIST = ['Dog', 'Cat', 'Rabbit', 'Bird', 'Hamster', 'Guinea Pig', 'Fish', 'Other']

export function AddPetPage() {
  const { refreshPets } = usePets()
  const { showToast } = useToast()
  const navigate = useNavigate()

  const [species, setSpecies] = useState('Dog')
  const [customSpecies, setCustomSpecies] = useState('')
  const [name, setName] = useState('')
  const [breed, setBreed] = useState('')
  const [ageYears, setAgeYears] = useState('')
  const [weightKg, setWeightKg] = useState('')
  const [gender, setGender] = useState('Female')
  const [microchipId, setMicrochipId] = useState('')
  const [vaccinationStatus, setVaccinationStatus] = useState('Up to Date')
  const [imageBase64, setImageBase64] = useState<string | undefined>(undefined)
  const [previewUrl, setPreviewUrl] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const handlePhotoChange = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    if (!file) return
    try {
      const encoded = await resizeImageToBase64(file, 512, 0.85)
      setImageBase64(encoded)
      setPreviewUrl(`data:image/jpeg;base64,${encoded}`)
    } catch {
      showToast({ title: 'Could not read image', variant: 'error' })
    }
  }

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    const finalSpecies = species === 'Other' ? customSpecies.trim() || 'Pet' : species
    const parsedWeight = Number(weightKg)

    if (!name.trim() || !breed.trim() || !ageYears.trim() || !Number.isFinite(parsedWeight) || parsedWeight <= 0) {
      setError('Please complete name, breed, age, and a valid positive weight.')
      return
    }

    setSaving(true)
    try {
      await petService.create({
        name: name.trim(),
        species: finalSpecies,
        breed: breed.trim(),
        age_years: ageYears.trim(),
        weight_kg: parsedWeight,
        gender,
        microchip_id: microchipId.trim() || null,
        vaccination_status: vaccinationStatus,
        image_base64: imageBase64,
      })
      await refreshPets()
      showToast({ title: 'Pet Added', description: `${name.trim()} is ready!`, variant: 'success' })
      navigate('/', { replace: true })
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to create pet profile'))
    } finally {
      setSaving(false)
    }
  }

  return (
    <AuthLayout title="Add Pet Profile" subtitle="Select species and enter your pet's details">
      <form onSubmit={handleSubmit} className="space-y-4">
        <div className="flex items-center justify-between">
          <Link
            to="/"
            className="inline-flex items-center gap-1.5 text-xs font-semibold text-ink-secondary hover:text-emerald-primary"
          >
            <ArrowLeft className="h-3.5 w-3.5" />
            Back to Dashboard
          </Link>
        </div>

        {error && (
          <div className="rounded-xl border border-alert-rose/30 bg-alert-rose-soft px-3.5 py-2.5 text-xs font-medium text-alert-rose">
            {error}
          </div>
        )}

        {/* Photo Upload */}
        <div className="flex items-center gap-4">
          <div className="flex h-16 w-16 shrink-0 items-center justify-center overflow-hidden rounded-2xl border border-border-subtle bg-mint-soft text-emerald-primary">
            {previewUrl ? (
              <img src={previewUrl} alt="Preview" className="h-full w-full object-cover" />
            ) : (
              <PawPrint className="h-7 w-7" />
            )}
          </div>
          <label className="inline-flex items-center gap-2 rounded-xl border border-border-subtle bg-soft-bg px-3 py-2 text-xs font-semibold text-emerald-dark hover:bg-mint-soft cursor-pointer">
            <Camera className="h-4 w-4" />
            <span>Upload Pet Photo</span>
            <input type="file" accept="image/*" onChange={(e) => void handlePhotoChange(e)} className="hidden" />
          </label>
        </div>

        <Card className="p-3 bg-soft-bg">
          <CardHeader className="p-0 pb-2">
            <div>
              <CardTitle className="text-xs">Select Species</CardTitle>
              <CardDescription className="text-[11px]">Tailors diet safety and AI guidance</CardDescription>
            </div>
          </CardHeader>
          <CardContent className="p-0 flex flex-wrap gap-1.5">
            {SPECIES_LIST.map((sp) => (
              <button
                key={sp}
                type="button"
                onClick={() => setSpecies(sp)}
                className={[
                  'rounded-full px-3 py-1 text-xs font-semibold transition-colors cursor-pointer',
                  species === sp
                    ? 'bg-emerald-primary text-white'
                    : 'border border-border-subtle bg-warm-pearl text-ink-secondary hover:bg-mint-soft',
                ].join(' ')}
              >
                {sp}
              </button>
            ))}
          </CardContent>
        </Card>

        {species === 'Other' && (
          <Input
            label="Specify Species"
            placeholder="e.g. Turtle, Parrot"
            value={customSpecies}
            onChange={(e) => setCustomSpecies(e.target.value)}
            requiredMark
          />
        )}

        <div className="grid gap-3 sm:grid-cols-2">
          <Input
            label="Pet Name"
            placeholder="e.g. Clover"
            value={name}
            onChange={(e) => setName(e.target.value)}
            required
            requiredMark
          />
          <Input
            label="Breed"
            placeholder="e.g. Holland Lop"
            value={breed}
            onChange={(e) => setBreed(e.target.value)}
            required
            requiredMark
          />
          <Input
            label="Age"
            placeholder="e.g. 1.2 yrs"
            value={ageYears}
            onChange={(e) => setAgeYears(e.target.value)}
            required
            requiredMark
          />
          <Input
            label="Weight (kg)"
            type="number"
            step="0.01"
            min="0.01"
            placeholder="e.g. 1.8"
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
            label="Microchip ID (Optional)"
            placeholder="#985142091"
            value={microchipId}
            onChange={(e) => setMicrochipId(e.target.value)}
          />
        </div>

        <Select
          label="Vaccination Status"
          value={vaccinationStatus}
          onChange={(e) => setVaccinationStatus(e.target.value)}
          options={[
            { value: 'Up to Date', label: 'Up to Date' },
            { value: 'Due Soon', label: 'Due Soon' },
            { value: 'Not Recorded', label: 'Not Recorded' },
          ]}
        />

        <Button type="submit" fullWidth size="lg" loading={saving}>
          Save Pet Profile
        </Button>
      </form>
    </AuthLayout>
  )
}
