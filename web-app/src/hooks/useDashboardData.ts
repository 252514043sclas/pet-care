import { useCallback, useEffect, useState } from 'react'
import {
  dashboardService,
  dietService,
  groomingService,
  healthService,
  petService,
  reminderService,
} from '@/services'
import type { DashboardData } from '@/services/dashboardService'
import type { DietSummary, MealEntry, MealSchedule } from '@/services/dietService'
import type { CareReminder, GroomingReminder } from '@/services/groomingService'
import type { HealthRecord, HealthScoreReport } from '@/services/healthService'
import type { WeightOverview } from '@/services/petService'
import type { AppointmentItem, MedicationItem, VaccinationItem } from '@/services/reminderService'
import { usePets } from '@/store/PetContext'

export interface DashboardBundle {
  dashboard: DashboardData | null
  healthScore: HealthScoreReport | null
  dietSummary: DietSummary | null
  feedingSchedule: MealSchedule[]
  meals: MealEntry[]
  vaccinations: VaccinationItem[]
  medications: MedicationItem[]
  groomingReminders: GroomingReminder[]
  careReminders: CareReminder[]
  appointments: AppointmentItem[]
  weightOverview: WeightOverview | null
  healthRecords: HealthRecord[]
}

const EMPTY_BUNDLE: DashboardBundle = {
  dashboard: null,
  healthScore: null,
  dietSummary: null,
  feedingSchedule: [],
  meals: [],
  vaccinations: [],
  medications: [],
  groomingReminders: [],
  careReminders: [],
  appointments: [],
  weightOverview: null,
  healthRecords: [],
}

export function useDashboardData() {
  const { activePet, isLoading: petsLoading } = usePets()
  const [data, setData] = useState<DashboardBundle>(EMPTY_BUNDLE)
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const refresh = useCallback(async () => {
    if (!activePet) {
      setData(EMPTY_BUNDLE)
      setError(null)
      return
    }

    const petId = activePet.id
    setIsLoading(true)
    setError(null)

    try {
      const [
        dashRes,
        scoreRes,
        dietSumRes,
        schedRes,
        mealsRes,
        vaxRes,
        medRes,
        groomRes,
        careRes,
        apptRes,
        weightRes,
        recordsRes,
      ] = await Promise.allSettled([
        dashboardService.getDashboard(),
        healthService.getHealthScore(petId),
        dietService.summary(petId),
        dietService.getSchedule(petId),
        dietService.getMeals(petId),
        reminderService.listVaccinations(),
        reminderService.listMedications(),
        groomingService.listGroomingReminders({ pet_id: petId }),
        groomingService.listCareReminders(),
        reminderService.listAppointments(),
        petService.getWeights(petId),
        healthService.getHealthRecords(petId),
      ])

      const allFailed = [dashRes, scoreRes, dietSumRes].every((r) => r.status === 'rejected')
      if (allFailed) {
        setError('Unable to load dashboard data from the server.')
      }

      setData({
        dashboard: dashRes.status === 'fulfilled' ? dashRes.value : null,
        healthScore: scoreRes.status === 'fulfilled' ? scoreRes.value : null,
        dietSummary: dietSumRes.status === 'fulfilled' ? dietSumRes.value : null,
        feedingSchedule: schedRes.status === 'fulfilled' ? schedRes.value : [],
        meals: mealsRes.status === 'fulfilled' ? mealsRes.value : [],
        vaccinations:
          vaxRes.status === 'fulfilled' ? vaxRes.value.filter((v) => v.pet_id === petId) : [],
        medications:
          medRes.status === 'fulfilled' ? medRes.value.filter((m) => m.pet_id === petId) : [],
        groomingReminders: groomRes.status === 'fulfilled' ? groomRes.value : [],
        careReminders:
          careRes.status === 'fulfilled' ? careRes.value.filter((c) => c.pet_id === petId) : [],
        appointments:
          apptRes.status === 'fulfilled' ? apptRes.value.filter((a) => a.pet_id === petId) : [],
        weightOverview: weightRes.status === 'fulfilled' ? weightRes.value : null,
        healthRecords: recordsRes.status === 'fulfilled' ? recordsRes.value : [],
      })
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load dashboard')
    } finally {
      setIsLoading(false)
    }
  }, [activePet])

  useEffect(() => {
    void refresh()
  }, [refresh])

  return {
    data,
    isLoading: petsLoading || isLoading,
    error,
    refresh,
  }
}
