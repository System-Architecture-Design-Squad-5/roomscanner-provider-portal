import { branchCities, getBranchCountry } from '../hooks/useBranches'
import type { BranchFormValues } from '../model/branch.types'

interface BranchFormProps {
  values: BranchFormValues
  error: string
  onClose: () => void
  onChange: (changes: Partial<BranchFormValues>) => void
  onSave: () => void
}

const controlClassName =
  'mt-[5px] block w-full min-w-0 rounded-[9px] border border-[#d1d1d0] bg-[#fafaf8] px-[14px] py-[10px] text-[15px] leading-[1.45] text-[#20262e] transition hover:border-[#9c906b] hover:bg-[#eee5bd] focus:bg-[#eee5bd] focus:shadow-[0_0_0_4px_#32558b2d] focus-visible:outline focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-[#77501e]'
const selectClassName = `${controlClassName} appearance-none pr-12`
const labelClassName = 'my-3 block text-sm text-[#52565c]'

function BranchForm({ values, error, onClose, onChange, onSave }: BranchFormProps) {
  return (
    <div
      className="fixed inset-0 z-[60] flex items-center justify-center bg-black/50 p-3 backdrop-blur-sm"
      onMouseDown={(event) => {
        if (event.target === event.currentTarget) onClose()
      }}
    >
      <section
        role="dialog"
        aria-modal="true"
        aria-labelledby="new-branch-title"
        className="relative max-h-[calc(100dvh-24px)] w-[min(560px,calc(100vw-24px))] overflow-y-auto rounded-xl border border-[#d1d1d0] bg-[#f8f7f4] p-[22px] text-[#20262e] shadow-[0_20px_64px_#0b1a1d3b] max-[610px]:p-4"
      >
        <div className="mb-[14px] flex items-center">
          <h2 id="new-branch-title" className="text-xl font-bold">
            New branch
          </h2>
          <button
            type="button"
            aria-label="Close dialog"
            onClick={onClose}
            className="ml-auto rounded-lg border-0 bg-transparent px-[9px] py-[7px] text-2xl text-[#52565c] transition hover:-translate-y-0.5 hover:bg-[#eee5bd] active:translate-y-px active:scale-[.98]"
          >
            ×
          </button>
        </div>

        <form
          onSubmit={(event) => {
            event.preventDefault()
            onSave()
          }}
        >
          <label className={labelClassName}>
            Branch name
            <input
              className={controlClassName}
              name="name"
              value={values.name}
              onChange={(event) => onChange({ name: event.target.value })}
              required
            />
          </label>

          <label className={labelClassName}>
            Street address
            <input
              className={controlClassName}
              name="address"
              value={values.address}
              onChange={(event) => onChange({ address: event.target.value })}
              required
            />
          </label>

          <label className={labelClassName}>
            City &amp; country
            <div className="relative mt-[5px]">
              <select
                className={selectClassName}
                name="city"
                value={values.city}
                onChange={(event) => onChange({ city: event.target.value })}
              >
                {branchCities.map((city) => (
                  <option key={city} value={city}>
                    {city}, {getBranchCountry(city)}
                  </option>
                ))}
              </select>
              <span
                aria-hidden="true"
                className="pointer-events-none absolute right-2 top-1/2 flex h-7 w-7 -translate-y-1/2 items-center justify-center rounded-full bg-[#e8e7e1] text-[#737780]"
              >
                <svg viewBox="0 0 12 12" className="h-3 w-3" fill="none">
                  <path
                    d="m3 4.5 3 3 3-3"
                    stroke="currentColor"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    strokeWidth="1.5"
                  />
                </svg>
              </span>
            </div>
          </label>

          {error && (
            <p className="mt-3 text-sm text-[#a62031]" role="alert">
              {error}
            </p>
          )}

          <div className="mt-[18px] flex flex-wrap justify-end gap-2 max-[610px]:[&_button]:flex-1">
            <button
              type="button"
              onClick={onClose}
              className="rounded-[9px] border border-[#d1d1d0] bg-[#fafaf8] px-[14px] py-[10px] font-bold text-[#20262e] transition hover:-translate-y-0.5 hover:border-[#9c906b] hover:bg-[#eee5bd] active:translate-y-px active:scale-[.98]"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="rounded-[9px] border border-[#32558b] bg-[#32558b] px-[14px] py-[10px] font-bold text-white shadow-[0_3px_#21406d] transition hover:-translate-y-0.5 hover:bg-[#274570] active:translate-y-px active:scale-[.98]"
            >
              Add branch
            </button>
          </div>
        </form>
      </section>
    </div>
  )
}

export default BranchForm
