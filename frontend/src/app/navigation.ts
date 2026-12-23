/** Main navigation, in display order. Paths must exist in routes.tsx. */
export const NAV_ITEMS = [
  { path: '/bookings', label: 'Bookings', icon: 'book' },
  { path: '/branches', label: 'Branches', icon: 'hotel' },
  { path: '/rooms', label: 'Rooms', icon: 'bed' },
  { path: '/search', label: 'Room search', icon: 'search' },
  { path: '/discounts', label: 'Discounts', icon: 'tag' },
  { path: '/ratings', label: 'Ratings', icon: 'star' },
  { path: '/pms', label: 'PMS subscription', icon: 'brand' },
  { path: '/profile', label: 'Profile', icon: 'user' },
] as const
