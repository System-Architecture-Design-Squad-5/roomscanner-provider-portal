import DataTable from '@/headless/data-table/DataTable'
import useBranches from '../hooks/useBranches'
import BranchCard from './BranchCard'
import BranchForm from './BranchForm'

export interface BranchProps {
  onViewRooms: (branchId: string) => void
}

function Branch({ onViewRooms }: BranchProps) {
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

  return (
    <section className="min-h-full bg-[#f1f0eb] py-6 md:py-8">
      <div className="mx-auto w-[92%] max-w-[1250px]">
        <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
          <h1 className="text-[22px] font-bold tracking-[-0.8px] text-[#20262e]">Properties</h1>
          <button
            type="button"
            onClick={openForm}
            className="rounded-[9px] border border-[#32558b] bg-[#32558b] px-[14px] py-[10px] font-bold text-white shadow-[0_3px_#21406d] transition hover:-translate-y-0.5 hover:bg-[#274570] active:translate-y-px active:scale-[.98]"
          >
            + Add branch
          </button>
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
            <BranchCard branch={branch} onViewRooms={onViewRooms} />
          )}
          emptyTemplate={
            <div className="rounded-xl border border-dashed border-[#c9c7bd] bg-white p-12 text-center">
              <h2 className="text-lg font-semibold text-[#20262e]">No branches found</h2>
              <p className="mt-2 text-sm text-[#737780]">
                Add your first branch to get started.
              </p>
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
