import { useEffect } from 'react'
import { useAppDispatch, useAppSelector } from '@/state/hooks'
import { activeBranchSelected } from '@/state/activeBranchSlice'
import DataTable from '@/headless/data-table/DataTable'
import useBranches from '../hooks/useBranches'
import BranchCard from './BranchCard'
import BranchForm from './BranchForm'

export interface BranchProps {
  onViewRooms: (branchId: string) => void
}

function Branch({ onViewRooms }: BranchProps) {
  const dispatch = useAppDispatch()
  const activeBranch = useAppSelector((state) => state.activeBranch.selection)
  const {
    branches,
    loadError,
    isFormOpen,
    draft,
    formError,
    openForm,
    closeForm,
    updateDraft,
    saveBranch,
  } = useBranches()

  useEffect(() => {
    if (!branches.length || branches.some((branch) => branch.id === activeBranch?.id)) return
    dispatch(
      activeBranchSelected({
        id: branches[0].id,
        country: branches[0].country,
        name: branches[0].name,
        city: branches[0].city,
      }),
    )
  }, [activeBranch?.id, branches, dispatch])

  function selectActiveBranch(branchId: string) {
    const branch = branches.find((item) => item.id === branchId)
    if (branch) {
      dispatch(
        activeBranchSelected({
          id: branch.id,
          country: branch.country,
          name: branch.name,
          city: branch.city,
        }),
      )
    }
  }

  return (
    <section className="min-h-full bg-[#f1f0eb] py-6 md:py-8">
      <div className="mx-auto w-[92%] max-w-[1250px]">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <h1 className="text-[22px] font-bold tracking-[-0.8px] text-[#20262e]">Properties</h1>
          <div className="flex flex-wrap items-center gap-3">
            <label className="flex items-center gap-2 text-sm font-medium text-[#52565c]">
              Active branch
              <select
                aria-label="Active branch"
                className="rounded-[9px] border border-[#d1d1d0] bg-white px-3 py-2 text-[#20262e]"
                value={activeBranch?.id ?? ''}
                onChange={(event) => selectActiveBranch(event.target.value)}
                disabled={!branches.length}
              >
                {branches.map((branch) => (
                  <option key={branch.id} value={branch.id}>
                    {branch.name} · {branch.city}
                  </option>
                ))}
              </select>
            </label>
            <button
              type="button"
              onClick={openForm}
              className="rounded-[9px] border border-[#32558b] bg-[#32558b] px-[14px] py-[10px] font-bold text-white shadow-[0_3px_#21406d] transition hover:-translate-y-0.5 hover:bg-[#274570] active:translate-y-px active:scale-[.98]"
            >
              + Add branch
            </button>
          </div>
        </div>

        {loadError && (
          <p className="mb-4 text-sm text-[#a62031]" role="alert">
            {loadError}
          </p>
        )}

        <DataTable
          rows={branches}
          columns={[{ key: 'name', header: 'Branch name', sortable: false }]}
          gridColumns={3}
          rowTemplate={(branch) => (
            <BranchCard
              branch={branch}
              onViewRooms={(branchId) => {
                selectActiveBranch(branch.id)
                onViewRooms(branchId)
              }}
            />
          )}
          emptyTemplate={
            <div className="rounded-xl border border-dashed border-[#c9c7bd] bg-white p-12 text-center">
              <h2 className="text-lg font-semibold text-[#20262e]">No branches found</h2>
              <p className="mt-2 text-sm text-[#737780]">Add your first branch to get started.</p>
            </div>
          }
        />
      </div>

      {isFormOpen && (
        <BranchForm
          values={draft}
          error={formError}
          onClose={closeForm}
          onChange={updateDraft}
          onSave={saveBranch}
        />
      )}
    </section>
  )
}

export default Branch
