/** Main navigation, in display order. Paths must exist in routes.tsx. */
export const NAV_ITEMS = [
  { path: '/bookings', label: 'Bookings' },
  { path: '/branches', label: 'Branches' },
  { path: '/rooms', label: 'Rooms' },
  { path: '/search', label: 'Room search' },
  { path: '/discounts', label: 'Discounts' },
  { path: '/ratings', label: 'Ratings' },
  { path: '/pms', label: 'PMS subscription' },
  { path: '/profile', label: 'Profile' },
] as const
