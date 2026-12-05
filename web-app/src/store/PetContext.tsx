import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import { getApiErrorMessage } from '@/services/apiClient'
import { petService } from '@/services/petService'
import { useAuth } from '@/store/AuthContext'
import { STORAGE_KEYS } from '@/store/storageKeys'
import type { Pet } from '@/types/api'

interface PetContextValue {
  pets: Pet[]
  activePet: Pet | null
  isLoading: boolean
  error: string | null
  refreshPets: () => Promise<void>
  selectPet: (petId: number) => Promise<void>
}

const PetContext = createContext<PetContextValue | null>(null)

export function PetProvider({ children }: { children: ReactNode }) {
  const { isAuthenticated, user } = useAuth()
  const [pets, setPets] = useState<Pet[]>([])
  const [activePet, setActivePet] = useState<Pet | null>(null)
  const [isLoading, setIsLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const refreshPets = useCallback(async () => {
    if (!isAuthenticated) {
      setPets([])
      setActivePet(null)
      return
    }
    setIsLoading(true)
    setError(null)
    try {
      const list = await petService.list()
      setPets(list)

      if (list.length === 0) {
        setActivePet(null)
        localStorage.removeItem(STORAGE_KEYS.ACTIVE_PET_ID)
        return
      }

      const storedId = Number(localStorage.getItem(STORAGE_KEYS.ACTIVE_PET_ID))
      const matched =
        list.find((p) => p.id === storedId) ??
        list.find((p) => p.is_active === 1 || p.is_active === true) ??
        list[0]

      setActivePet(matched)
      localStorage.setItem(STORAGE_KEYS.ACTIVE_PET_ID, String(matched.id))
    } catch (err) {
      setError(getApiErrorMessage(err, 'Unable to load pet profiles'))
    } finally {
      setIsLoading(false)
    }
  }, [isAuthenticated])

  useEffect(() => {
    if (isAuthenticated && user) {
      void refreshPets()
    } else {
      setPets([])
      setActivePet(null)
      setError(null)
    }
  }, [isAuthenticated, user, refreshPets])

  const selectPet = useCallback(
    async (petId: number) => {
      const target = pets.find((p) => p.id === petId)
      if (target) {
        setActivePet(target)
        localStorage.setItem(STORAGE_KEYS.ACTIVE_PET_ID, String(petId))
      }
      try {
        const updated = await petService.setActive(petId)
        setPets((prev) =>
          prev.map((p) => ({
            ...p,
            is_active: p.id === updated.id ? 1 : 0,
          })),
        )
        setActivePet(updated)
      } catch (err) {
        setError(getApiErrorMessage(err, 'Failed to switch pet'))
        await refreshPets()
      }
    },
    [pets, refreshPets],
  )

  return (
    <PetContext.Provider
      value={{
        pets,
        activePet,
        isLoading,
        error,
        refreshPets,
        selectPet,
      }}
    >
      {children}
    </PetContext.Provider>
  )
}

export function usePets(): PetContextValue {
  const ctx = useContext(PetContext)
  if (!ctx) {
    throw new Error('usePets must be used within a PetProvider')
  }
  return ctx
}
