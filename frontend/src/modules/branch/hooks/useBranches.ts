import { useEffect, useState } from 'react'
import type { Branch, BranchFormValues } from '../model/branch.types'

const initialBranches: Branch[] = [
  { id: 1, name: 'Coral Bay', city: 'Da Nang', address: '18 Vo Nguyen Giap' },
  { id: 2, name: 'Old Town', city: 'Hoi An', address: '24 Tran Phu' },
]

const emptyDraft: BranchFormValues = {
  name: '',
  address: '',
  city: 'Da Nang',
}

export const branchCities = ['Da Nang', 'Hoi An', 'Bangkok', 'Phuket']

export function getBranchCountry(city: string) {
  return branchCities.indexOf(city) < 2 ? 'Vietnam' : 'Thailand'
}

function useBranches() {
  const [branches, setBranches] = useState(initialBranches)
  const [isFormOpen, setIsFormOpen] = useState(false)
  const [draft, setDraft] = useState<BranchFormValues>(emptyDraft)
  const [formError, setFormError] = useState('')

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

  function saveBranch() {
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

    const id = Math.max(0, ...branches.map((branch) => branch.id)) + 1
    setBranches((current) => [...current, { ...draft, id, name: draft.name.trim(), address: draft.address.trim() }])
    closeForm()
  }

  return {
    branches,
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
