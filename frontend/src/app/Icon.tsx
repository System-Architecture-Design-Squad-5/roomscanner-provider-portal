/** Line icons copied from RoomScanner-v31.html. */
const PATHS = {
  brand:
    'M17.5 10a7.5 7.5 0 1 1-15 0 7.5 7.5 0 0 1 15 0zM15.4 15.4l5.6 5.6M7.4 14V6.3h5.2V14M6.8 14h6.4M10.9 10.4h.15',
  book: 'M6 4h12a2 2 0 0 1 2 2v13H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM8 8h8m-8 4h6M6 19a2 2 0 0 1 0-4h14',
  hotel: 'M3 21h18M6 21V6l6-3 6 3v15M10 21v-4h4v4M9 8h1m4 0h1m-6 4h1m4 0h1',
  bed: 'M3 18V7m18 11v-5a3 3 0 0 0-3-3h-7v5M3 15h18M4 10h4a2 2 0 0 1 2 2v3',
  search: 'M15.5 10a5.5 5.5 0 1 1-11 0 5.5 5.5 0 0 1 11 0zM14 14l6 6',
  tag: 'M3 4h8l10 10-7 7L3 10zM7.5 8h.01',
  star: 'M12 3l2.8 5.7 6.2.9-4.5 4.4 1.1 6.2-5.6-3-5.6 3 1.1-6.2L3 9.6l6.2-.9z',
  user: 'M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2M16 8a4 4 0 1 1-8 0 4 4 0 0 1 8 0z',
  out: 'M10 4H4v16h6m3-12 5 4-5 4m-4-4h12',
}

export type IconName = keyof typeof PATHS

export function Icon({ name, size = 21 }: { name: IconName; size?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.7"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d={PATHS[name]} />
    </svg>
  )
}
