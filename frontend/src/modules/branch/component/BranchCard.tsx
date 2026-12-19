import type { Branch } from '../model/branch.types'
import { getBranchCountry } from '../hooks/useBranches'

interface BranchCardProps {
  branch: Branch
  onViewRooms: (branchId: number) => void
}

function BranchCard({ branch, onViewRooms }: BranchCardProps) {
  return (
    <article className="min-w-0 overflow-hidden rounded-[15px] border border-[#d1d1d0] bg-[#f8f7f4] p-[19px_21px] transition duration-200 hover:-translate-y-[3px] hover:border-[#32558b] hover:shadow-[0_8px_20px_#0c092b22]">
      <svg
        aria-hidden="true"
        viewBox="0 0 28 28"
        className="mb-3 h-7 w-7 text-[#32558b]"
        fill="none"
        stroke="currentColor"
        strokeLinecap="round"
        strokeLinejoin="round"
        strokeWidth="1.7"
      >
        <path d="M4.5 24V7.5h19V24M2.5 24h23M8.5 11h2m7 0h2m-11 4h2m7 0h2m-11 4h2m7 0h2M12 24v-4h4v4" />
        <path d="M3 7.5 14 3l11 4.5" />
      </svg>

      <h2 className="mb-2 text-[22px] font-bold tracking-[-0.8px] text-[#20262e]">
        {branch.name}
      </h2>
      <p className="mb-3 break-words text-[15px] leading-relaxed text-[#525b5b]">
        {branch.address}, {branch.city}, {getBranchCountry(branch.city)}
      </p>
      <button
        type="button"
        onClick={() => onViewRooms(branch.id)}
        className="mt-2 rounded-[9px] border border-[#32558b] bg-[#32558b] px-[14px] py-[10px] font-bold text-white shadow-[0_3px_#21406d] transition hover:-translate-y-0.5 hover:bg-[#274570] active:translate-y-px active:scale-[.98]"
      >
        View rooms
      </button>
    </article>
  )
}

export default BranchCard
