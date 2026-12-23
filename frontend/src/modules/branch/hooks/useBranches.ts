import { useEffect, useState } from 'react'
import { mockBranches } from '../mockData'
import { branchService } from '../service/branchService'
import type { BranchCountry } from '../model/branch.types'
import type { Branch, BranchFormValues } from '../model/branch.types'

const emptyDraft: BranchFormValues = {
  name: '',
  address: '',
  city: 'Da Nang',
}

const USE_MOCK_DATA = true

export const branchCities = ['Da Nang', 'Hoi An', 'Singapore']

export function getBranchCountry(city: string) {
  if (city === 'Da Nang' || city === 'Hoi An') return 'Vietnam'
  if (city === 'Singapore') return 'Singapore'
  return 'Unknown'
}

function getBranchCountryCode(city: string): BranchCountry | null {
  if (city === 'Da Nang' || city === 'Hoi An') return 'VN'
  if (city === 'Singapore') return 'SG'
  return null
}

function useBranches() {
  const [branches, setBranches] = useState<Branch[]>(USE_MOCK_DATA ? mockBranches : [])
  const [isFormOpen, setIsFormOpen] = useState(false)
  const [draft, setDraft] = useState<BranchFormValues>(emptyDraft)
  const [formError, setFormError] = useState('')
  const [loadError, setLoadError] = useState('')

  useEffect(() => {
    if (USE_MOCK_DATA) return

    let cancelled = false

    async function loadBranches() {
      try {
        const [vietnamBranches, singaporeBranches] = await Promise.all([
          branchService.list('VN'),
          branchService.list('SG'),
        ])

        if (!cancelled) {
          setBranches([...vietnamBranches, ...singaporeBranches])
          setLoadError('')
        }
      } catch (error) {
        if (!cancelled) {
          setLoadError(error instanceof Error ? error.message : 'Could not load branches.')
        }
      }
    }

    void loadBranches()
    return () => {
      cancelled = true
    }
  }, [])

  useEffect(() => {
    if (!isFormOpen) return

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') closeForm()
    }

    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [isFormOpen])

  function openForm() {
    setDraft({ ...emptyDraft })
    setFormError('')
    setIsFormOpen(true)
  }

  function closeForm() {
    setIsFormOpen(false)
    setDraft({ ...emptyDraft })
    setFormError('')
  }

  function updateDraft(changes: Partial<BranchFormValues>) {
    setDraft((current) => ({ ...current, ...changes }))
    setFormError('')
  }

  async function saveBranch() {
    if (!draft.name.trim()) {
      setFormError('Branch name is required.')
      return
    }
    if (!draft.address.trim()) {
      setFormError('Street address is required.')
      return
    }
    if (!branchCities.includes(draft.city)) {
      setFormError('Choose a valid city.')
      return
    }

    const country = getBranchCountryCode(draft.city)
    if (!country) {
      setFormError('Choose a city in Vietnam or Singapore.')
      return
    }

    if (USE_MOCK_DATA) {
      const branch: Branch = {
        id: crypto.randomUUID(),
        name: draft.name.trim(),
        address: draft.address.trim(),
        city: draft.city,
        country,
      }
      setBranches((current) => [...current, branch])
      closeForm()
      return
    }

    try {
      const branch = await branchService.create({
        ...draft,
        name: draft.name.trim(),
        address: draft.address.trim(),
        country,
      })
      setBranches((current) => [...current, branch])
      closeForm()
    } catch (error) {
      setFormError(error instanceof Error ? error.message : 'Could not save branch.')
    }
  }

  return {
    branches,
    loadError,
    isFormOpen,
    draft,
    formError,
    openForm,
    closeForm,
    updateDraft,
    saveBranch,
  }
}

export default useBranches
