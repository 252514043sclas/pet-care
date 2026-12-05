import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { BookmarkCheck, FileText, HeartPulse, Plus, Search, Trash2 } from 'lucide-react'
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
import { useDebounce } from '@/hooks/useDebounce'
import { AppShell } from '@/layouts/AppShell'
import { getApiErrorMessage, healthService } from '@/services'
import type { ConditionGuide, HealthRecord, HealthScoreReport } from '@/services/healthService'
import { usePets } from '@/store/PetContext'

export function HealthPage() {
  const { activePet } = usePets()
  const { showToast } = useToast()

  const [scoreReport, setScoreReport] = useState<HealthScoreReport | null>(null)
  const [records, setRecords] = useState<HealthRecord[]>([])
  const [conditions, setConditions] = useState<ConditionGuide[]>([])
  const [savedReports, setSavedReports] = useState<Array<Record<string, unknown>>>([])
  const [selectedCondition, setSelectedCondition] = useState<ConditionGuide | null>(null)
  const [searchQuery, setSearchQuery] = useState('')
  const debouncedQuery = useDebounce(searchQuery, 200)

  const [recordOpen, setRecordOpen] = useState(false)
  const [editingRecord, setEditingRecord] = useState<HealthRecord | null>(null)
  const [recordType, setRecordType] = useState('Checkup')
  const [title, setTitle] = useState('')
  const [severity, setSeverity] = useState('Normal')
  const [recordedDate, setRecordedDate] = useState(() => new Date().toISOString().slice(0, 10))
  const [vetName, setVetName] = useState('')
  const [description, setDescription] = useState('')
  const [saving, setSaving] = useState(false)

  const loadAll = useCallback(async () => {
    const condPromise = healthService.getConditions().then(setConditions).catch(() => {})
    const repPromise = healthService.getSavedReports().then(setSavedReports).catch(() => {})
    if (!activePet) {
      setScoreReport(null)
      setRecords([])
      await Promise.all([condPromise, repPromise])
      return
    }
    const petId = activePet.id
    await Promise.all([
      condPromise,
      repPromise,
      healthService.getHealthScore(petId).then(setScoreReport).catch(() => {}),
      healthService.getHealthRecords(petId).then(setRecords).catch(() => {}),
    ])
  }, [activePet])

  useEffect(() => {
    void loadAll()
  }, [loadAll])

  const openAddDialog = () => {
    setEditingRecord(null)
    setRecordType('Checkup')
    setTitle('')
    setSeverity('Normal')
    setRecordedDate(new Date().toISOString().slice(0, 10))
    setVetName('')
    setDescription('')
    setRecordOpen(true)
  }

  const openEditDialog = (rec: HealthRecord) => {
    setEditingRecord(rec)
    setRecordType(rec.record_type)
    setTitle(rec.title)
    setSeverity(rec.severity)
    setRecordedDate(rec.recorded_date)
    setVetName(rec.vet_name ?? '')
    setDescription(rec.description ?? '')
    setRecordOpen(true)
  }

  const handleSaveRecord = async (e: FormEvent) => {
    e.preventDefault()
    if (!activePet || !title.trim()) return
    setSaving(true)
    try {
      const payload = {
        record_type: recordType,
        title: title.trim(),
        severity,
        recorded_date: recordedDate,
        vet_name: vetName.trim() || undefined,
        description: description.trim() || undefined,
      }
      if (editingRecord) {
        await healthService.updateHealthRecord(activePet.id, editingRecord.id, payload)
        showToast({ title: 'Health record updated', variant: 'success' })
      } else {
        await healthService.addHealthRecord(activePet.id, payload)
        showToast({ title: 'Health record added', variant: 'success' })
      }
      setRecordOpen(false)
      await loadAll()
    } catch (err) {
      showToast({ title: 'Save failed', description: getApiErrorMessage(err), variant: 'error' })
    } finally {
      setSaving(false)
    }
  }

  const handleDeleteRecord = async (recId: number) => {
    if (!activePet) return
    try {
      await healthService.deleteHealthRecord(activePet.id, recId)
      await loadAll()
      showToast({ title: 'Record removed', variant: 'info' })
    } catch (err) {
      showToast({ title: 'Delete failed', description: getApiErrorMessage(err), variant: 'error' })
    }
  }

  const handleSaveSnapshot = async () => {
    if (!activePet) return
    try {
      await healthService.saveReport({
        pet_id: activePet.id,
        report_title: `${activePet.name} Health Snapshot (${new Date().toLocaleDateString()})`,
        report_data: { score: scoreReport?.score, status: scoreReport?.status_label, records_count: records.length },
      })
      showToast({ title: 'Health report saved', variant: 'success' })
      await loadAll()
    } catch (err) {
      showToast({ title: 'Failed to save report', description: getApiErrorMessage(err), variant: 'error' })
    }
  }

  const openConditionDetail = async (id: number) => {
    try {
      const detail = await healthService.getConditionDetail(id)
      setSelectedCondition(detail)
    } catch {
      showToast({ title: 'Unable to load guide details', variant: 'error' })
    }
  }

  const filteredConditions = conditions.filter(
    (c) =>
      c.condition_name.toLowerCase().includes(debouncedQuery.toLowerCase()) ||
      c.species.toLowerCase().includes(debouncedQuery.toLowerCase()),
  )

  return (
    <AppShell pageTitle="Health Score & Records">
      <div className="space-y-6">
        {/* Health Score Card */}
        {activePet && (
          <Card className="p-5 sm:p-6">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex items-center gap-4">
                <div className="flex h-16 w-16 shrink-0 items-center justify-center rounded-2xl bg-mint-soft text-emerald-primary">
                  <HeartPulse className="h-8 w-8" />
                </div>
                <div>
                  <div className="flex items-center gap-2">
                    <h2 className="text-xl font-bold text-emerald-dark">
                      {scoreReport?.has_sufficient_data && scoreReport.score !== null
                        ? `${scoreReport.score} / 100`
                        : 'Not Enough Data'}
                    </h2>
                    <Badge variant="mint">{scoreReport?.status_label ?? 'Pending'}</Badge>
                  </div>
                  <p className="mt-1 text-xs text-ink-secondary">
                    Calculated dynamically for {activePet.name} from medical records, scans, weights,
                    and vaccination status.
                  </p>
                </div>
              </div>
              <div className="flex flex-wrap gap-2">
                <Button variant="outline" size="sm" leftIcon={<BookmarkCheck className="h-3.5 w-3.5" />} onClick={() => void handleSaveSnapshot()}>
                  Save Report
                </Button>
                <Button size="sm" leftIcon={<Plus className="h-3.5 w-3.5" />} onClick={openAddDialog}>
                  Add Health Record
                </Button>
              </div>
            </div>

            {scoreReport?.breakdown && scoreReport.breakdown.length > 0 && (
              <div className="mt-5 grid gap-3 border-t border-border-subtle pt-4 sm:grid-cols-2 lg:grid-cols-3">
                {scoreReport.breakdown.map((b, i) => (
                  <div key={i} className="rounded-xl border border-border-subtle bg-soft-bg p-3">
                    <div className="flex items-center justify-between">
                      <span className="text-xs font-bold text-emerald-dark">{b.factor}</span>
                      <Badge variant={b.impact >= 0 ? 'emerald' : 'rose'}>
                        {b.impact >= 0 ? `+${b.impact}` : b.impact}
                      </Badge>
                    </div>
                    <p className="mt-1 text-xs text-ink-secondary">{b.description}</p>
                  </div>
                ))}
              </div>
            )}
          </Card>
        )}

        {/* Health Records CRUD + Condition Guides */}
        <div className="grid gap-6 lg:grid-cols-2">
          <Card>
            <CardHeader>
              <div>
                <CardTitle>Medical &amp; Health Records ({records.length})</CardTitle>
                <CardDescription>Checkups, vet visits, symptoms &amp; medications</CardDescription>
              </div>
              {activePet && (
                <Button size="sm" variant="secondary" onClick={openAddDialog}>
                  + Add
                </Button>
              )}
            </CardHeader>
            <CardContent className="space-y-2.5">
              {!activePet ? (
                <p className="text-sm text-ink-muted">Select or add a pet first.</p>
              ) : records.length === 0 ? (
                <p className="text-sm text-ink-muted">No health records logged yet.</p>
              ) : (
                records.map((rec) => (
                  <div
                    key={rec.id}
                    className="flex items-start justify-between gap-3 rounded-xl border border-border-subtle bg-soft-bg p-3.5"
                  >
                    <div className="space-y-1 cursor-pointer" onClick={() => openEditDialog(rec)}>
                      <div className="flex items-center gap-2">
                        <span className="text-sm font-bold text-emerald-dark">{rec.title}</span>
                        <Badge
                          variant={
                            rec.severity === 'Severe'
                              ? 'rose'
                              : rec.severity === 'Moderate'
                                ? 'amber'
                                : 'emerald'
                          }
                        >
                          {rec.severity}
                        </Badge>
                      </div>
                      <p className="text-xs text-ink-secondary">
                        {rec.record_type} • {rec.recorded_date}
                        {rec.vet_name ? ` • Dr. ${rec.vet_name}` : ''}
                      </p>
                      {rec.description && <p className="text-xs text-ink-muted">{rec.description}</p>}
                    </div>
                    <button
                      type="button"
                      onClick={() => void handleDeleteRecord(rec.id)}
                      aria-label="Delete health record"
                      className="rounded-lg p-1.5 text-alert-rose hover:bg-alert-rose-soft cursor-pointer"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                ))
              )}
            </CardContent>
          </Card>

          <Card>
            <CardHeader>
              <div>
                <CardTitle>Condition &amp; Disease Guides</CardTitle>
                <CardDescription>Veterinary reference guides (tap to view steps)</CardDescription>
              </div>
            </CardHeader>
            <CardContent className="space-y-3">
              <Input
                placeholder="Search condition or species..."
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                leftIcon={<Search className="h-4 w-4" />}
              />
              <div className="space-y-2">
                {filteredConditions.length === 0 ? (
                  <p className="text-sm text-ink-muted">No matching condition guides found.</p>
                ) : (
                  filteredConditions.map((c) => (
                    <button
                      key={c.id}
                      type="button"
                      onClick={() => void openConditionDetail(c.id)}
                      className="flex w-full items-center justify-between rounded-xl border border-border-subtle bg-soft-bg p-3 text-left transition-colors hover:border-mint-sage cursor-pointer"
                    >
                      <div>
                        <p className="text-sm font-semibold text-emerald-dark">{c.condition_name}</p>
                        <p className="text-xs text-ink-secondary">{c.species}</p>
                      </div>
                      <Badge variant="amber">{c.severity}</Badge>
                    </button>
                  ))
                )}
              </div>
            </CardContent>
          </Card>
        </div>

        {/* Saved Reports */}
        {savedReports.length > 0 && (
          <Card>
            <CardHeader>
              <div>
                <CardTitle>Saved Health Reports ({savedReports.length})</CardTitle>
              </div>
            </CardHeader>
            <CardContent className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
              {savedReports.map((rep, idx) => (
                <div key={String(rep.id ?? idx)} className="flex items-start gap-2.5 rounded-xl border border-border-subtle bg-soft-bg p-3">
                  <FileText className="mt-0.5 h-4 w-4 shrink-0 text-mint-sage" />
                  <div className="text-xs">
                    <p className="font-semibold text-emerald-dark">{String(rep.report_title ?? 'Report')}</p>
                    <p className="text-ink-muted">{String(rep.saved_at ?? '')}</p>
                  </div>
                </div>
              ))}
            </CardContent>
          </Card>
        )}
      </div>

      {/* Add/Edit Health Record Dialog */}
      <Dialog
        open={recordOpen}
        onClose={() => setRecordOpen(false)}
        title={editingRecord ? 'Edit Health Record' : 'Add Health Record'}
        footer={
          <>
            <Button variant="outline" size="sm" onClick={() => setRecordOpen(false)}>
              Cancel
            </Button>
            <Button size="sm" loading={saving} type="submit" form="health-rec-form">
              Save Record
            </Button>
          </>
        }
      >
        <form id="health-rec-form" onSubmit={handleSaveRecord} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Select
              label="Record Type"
              value={recordType}
              onChange={(e) => setRecordType(e.target.value)}
              options={[
                { value: 'Checkup', label: 'Checkup' },
                { value: 'Vet Visit', label: 'Vet Visit' },
                { value: 'Symptom', label: 'Symptom' },
                { value: 'Medication', label: 'Medication' },
                { value: 'Surgery', label: 'Surgery' },
                { value: 'General', label: 'General' },
              ]}
            />
            <Select
              label="Severity"
              value={severity}
              onChange={(e) => setSeverity(e.target.value)}
              options={[
                { value: 'Normal', label: 'Normal' },
                { value: 'Mild', label: 'Mild' },
                { value: 'Moderate', label: 'Moderate' },
                { value: 'Severe', label: 'Severe' },
              ]}
            />
          </div>
          <Input label="Title" value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Annual Wellness Checkup" required requiredMark />
          <div className="grid gap-3 sm:grid-cols-2">
            <Input label="Date" type="date" value={recordedDate} onChange={(e) => setRecordedDate(e.target.value)} required requiredMark />
            <Input label="Vet / Clinic Name" value={vetName} onChange={(e) => setVetName(e.target.value)} placeholder="Optional" />
          </div>
          <TextArea label="Notes / Observations" value={description} onChange={(e) => setDescription(e.target.value)} placeholder="Clinical notes or observed symptoms..." />
        </form>
      </Dialog>

      {/* Condition Guide Detail Dialog */}
      <Dialog
        open={Boolean(selectedCondition)}
        onClose={() => setSelectedCondition(null)}
        title={selectedCondition?.condition_name ?? ''}
        description={`${selectedCondition?.species ?? ''} • ${selectedCondition?.badge ?? 'Example only · Vet exam needed'}`}
        footer={<Button size="sm" onClick={() => setSelectedCondition(null)}>Close</Button>}
      >
        {selectedCondition && (
          <div className="space-y-3 text-sm">
            <p className="text-ink-primary">{selectedCondition.description}</p>
            {selectedCondition.causes && (
              <div>
                <p className="text-xs font-bold uppercase text-ink-muted">Possible Causes</p>
                <p className="mt-1 text-ink-secondary">{selectedCondition.causes}</p>
              </div>
            )}
            {selectedCondition.interim_steps && selectedCondition.interim_steps.length > 0 && (
              <div>
                <p className="text-xs font-bold uppercase text-ink-muted">Safe Interim Care</p>
                <ul className="mt-1 list-disc pl-5 space-y-1 text-ink-secondary">
                  {selectedCondition.interim_steps.map((s, idx) => (
                    <li key={idx}>{s}</li>
                  ))}
                </ul>
              </div>
            )}
            {selectedCondition.vet_warning && (
              <div className="rounded-xl border border-alert-rose/30 bg-alert-rose-soft p-3 text-xs font-medium text-alert-rose">
                {selectedCondition.vet_warning}
              </div>
            )}
          </div>
        )}
      </Dialog>
    </AppShell>
  )
}
