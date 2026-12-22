import ImageUploader from '@/headless/image-uploader/imageUploader'
import type { RoomBranchOption, RoomFormValues } from '../model/room.types'

interface EditRoomProps {
  values: RoomFormValues
  mode: 'create' | 'edit'
  branches: RoomBranchOption[]
  formError: string
  clearPhotos: boolean
  onClose: () => void
  onChange: (changes: Partial<RoomFormValues>) => void
  onBranchChange: (providerName: string) => void
  onFeatureToggle: (feature: string) => void
  onClearPhotosChange: (checked: boolean) => void
  onSave: () => void
}

const roomTypes = ['Bunk Bed', 'Single/Twin Bed', 'Double Bed']
const amenities = ['Free WiFi', 'Kitchen', 'Washing Machine', 'Pets Allowed']

function EditRoom({
  values,
  mode,
  branches,
  formError,
  clearPhotos,
  onClose,
  onChange,
  onBranchChange,
  onFeatureToggle,
  onClearPhotosChange,
  onSave,
}: EditRoomProps) {
  const isNew = mode === 'create'
  const roomId = isNew ? 'new' : 'edit'
  const controlClassName =
    'block w-full min-w-0 rounded-[9px] border border-[#d1d1d0] bg-[#fafaf8] px-[14px] py-[10px] text-[15px] leading-[1.45] text-[#20262e] transition hover:border-[#9c906b] hover:bg-[#eee5bd] focus:bg-[#eee5bd] focus:shadow-[0_0_0_4px_#32558b2d] focus-visible:outline focus-visible:outline-3 focus-visible:outline-offset-2 focus-visible:outline-[#77501e]'
  const selectClassName = `${controlClassName} appearance-none pr-12`
  const labelClassName = 'my-3 block text-sm text-[#52565c]'
  const dropdownIndicator = (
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
  )

  return (
    <div className="fixed inset-0 z-[60] flex items-center justify-center p-3">
      <button
        type="button"
        aria-label="Close edit room"
        onClick={onClose}
        className="absolute inset-0 bg-black/50 backdrop-blur-sm"
      />

      <section
        role="dialog"
        aria-modal="true"
        aria-labelledby="edit-room-title"
        className="relative z-10 max-h-[calc(100dvh-24px)] w-[min(560px,calc(100vw-24px))] overflow-y-auto rounded-xl border border-[#d1d1d0] bg-[#f8f7f4] p-[22px] text-[#20262e] shadow-[0_20px_64px_#0b1a1d3b] max-[610px]:p-4"
      >
        <div className="mb-[14px] flex items-center">
          <h2 id="edit-room-title" className="text-xl font-bold">
            {isNew ? 'New listing' : 'Edit room'}
          </h2>
          <button
            type="button"
            aria-label="Close dialog"
            onClick={onClose}
            className="ml-auto rounded-lg border-0 bg-transparent px-[9px] py-[7px] text-2xl text-[#52565c] transition hover:-translate-y-0.5 hover:border-[#d1d1d0] hover:bg-[#eee5bd] active:translate-y-px active:scale-[.98]"
          >
            ×
          </button>
        </div>

        <div>
          <label className={labelClassName}>
            Listing name
            <input
              className={`mt-[5px] ${controlClassName}`}
              name="name"
              value={values.name}
              onChange={(event) => onChange({ name: event.target.value })}
              required
            />
          </label>

          <label className={labelClassName}>
            Branch
            <div className="relative mt-[5px]">
              <select
                className={`${selectClassName} disabled:cursor-not-allowed disabled:bg-[#f1f0eb] disabled:text-[#737780] disabled:opacity-100`}
                name="branch"
                value={values.providerName}
                disabled={!isNew}
                onChange={(event) => onBranchChange(event.target.value)}
              >
                {isNew ? (
                  branches.map((branch) => (
                    <option key={branch.providerName} value={branch.providerName}>
                      {branch.name}
                    </option>
                  ))
                ) : (
                  <option value={values.providerName}>
                    {values.providerName} · {values.location}
                  </option>
                )}
              </select>
              {dropdownIndicator}
            </div>
          </label>

          <label className={labelClassName}>
            Room type
            <div className="relative mt-[5px]">
              <select
                className={selectClassName}
                name="type"
                value={values.type}
                onChange={(event) => onChange({ type: event.target.value })}
              >
                {roomTypes.map((type) => (
                  <option key={type} value={type}>
                    {type}
                  </option>
                ))}
              </select>
              {dropdownIndicator}
            </div>
          </label>

          <div className="grid grid-cols-2 gap-2.5">
            <label className={labelClassName}>
              Quantity
              <input
                className={`mt-[5px] ${controlClassName}`}
                name="qty"
                type="number"
                value={values.quantity}
                min="1"
                required
                onChange={(event) => onChange({ quantity: Number(event.target.value) })}
              />
            </label>
            <label className={labelClassName}>
              Nightly rate (USD)
              <input
                className={`mt-[5px] ${controlClassName}`}
                name="price"
                type="number"
                value={values.price}
                min="1"
                step="0.01"
                required
                onChange={(event) => onChange({ price: Number(event.target.value) })}
              />
            </label>
          </div>

          <label className={labelClassName}>
            Maximum occupancy
            <input
              className={`mt-[5px] ${controlClassName}`}
              name="maxOccupancy"
              type="number"
              value={values.maxOccupancy}
              min="1"
              step="1"
              required
              onChange={(event) => onChange({ maxOccupancy: Number(event.target.value) })}
            />
          </label>

          <div className="grid grid-cols-2 gap-2.5">
            <label className={labelClassName}>
              Room size (m²)
              <input
                className={`mt-[5px] ${controlClassName}`}
                name="sizeSqm"
                type="number"
                value={values.sizeSqm}
                min="0.1"
                step="0.1"
                required
                onChange={(event) => onChange({ sizeSqm: Number(event.target.value) })}
              />
            </label>
            <label className={labelClassName}>
              Bed count
              <input
                className={`mt-[5px] ${controlClassName}`}
                name="bedCount"
                type="number"
                value={values.bedCount}
                min="1"
                step="1"
                required
                onChange={(event) => onChange({ bedCount: Number(event.target.value) })}
              />
            </label>
          </div>

          <label className={labelClassName}>
            Description
            <textarea
              className={`mt-[5px] ${controlClassName}`}
              name="description"
              value={values.description}
              rows={3}
              onChange={(event) => onChange({ description: event.target.value })}
            />
          </label>

          {amenities.map((amenity) => (
            <label
              key={amenity}
              className={`${labelClassName} [&:has(input:checked)]:text-[#21633b]`}
            >
              <input
                className="mr-1 h-4 w-4 align-middle accent-[#32558b]"
                type="checkbox"
                name="tags"
                value={amenity}
                checked={values.features.includes(amenity)}
                onChange={() => onFeatureToggle(amenity)}
              />{' '}
              {amenity}
            </label>
          ))}

          <label className={labelClassName}>
            Premium policy
            <div className="relative mt-[5px]">
              <select
                className={selectClassName}
                name="policy"
                value={values.premiumDiscount}
                onChange={(event) => onChange({ premiumDiscount: Number(event.target.value) })}
              >
                <option value={0}>No discount</option>
                <option value={10}>Sea breeze · 10%</option>
              </select>
              {dropdownIndicator}
            </div>
          </label>

          <label className={labelClassName} htmlFor={`room-photos-${roomId}`}>
            Replace photos · up to 6
          </label>
          <div className="[&>div>input[type=file]]:mt-[5px] [&>div>input[type=file]]:block [&>div>input[type=file]]:w-full [&>div>button]:!border-[#32558b] [&>div>button]:!bg-[#32558b] [&>div>button]:!text-white [&>div>button]:hover:!bg-[#274570]">
            <ImageUploader
              inputId={`room-photos-${roomId}`}
              inputClassName="block w-full cursor-pointer rounded-[9px] border border-[#d1d1d0] bg-[#fafaf8] px-3 py-2 text-sm text-[#52565c] file:mr-3 file:rounded-md file:border file:border-[#d1d1d0] file:bg-[#f1f0eb] file:px-3 file:py-2 file:text-sm file:font-semibold file:text-[#20262e] file:transition hover:file:bg-[#eee5bd]"
              maxImage={6}
              maxFileSize={Number.MAX_SAFE_INTEGER}
              onUpload={() => undefined}
            />
          </div>

          {!isNew && values.images.length > 0 && (
            <label className={labelClassName}>
              <input
                className="mr-1 h-4 w-4 align-middle accent-[#32558b]"
                type="checkbox"
                name="clear"
                checked={clearPhotos}
                onChange={(event) => onClearPhotosChange(event.target.checked)}
              />{' '}
              Clear photos
            </label>
          )}

          {formError && (
            <p className="mt-3 text-sm text-[#a62031]" role="alert">
              {formError}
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
              type="button"
              onClick={onSave}
              className="rounded-[9px] border border-[#32558b] bg-[#32558b] px-[14px] py-[10px] font-bold text-white shadow-[0_3px_#21406d] transition hover:-translate-y-0.5 hover:bg-[#274570] active:translate-y-px active:scale-[.98]"
            >
              Save changes
            </button>
          </div>
        </div>
      </section>
    </div>
  )
}

export default EditRoom
