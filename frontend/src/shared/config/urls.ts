/** Gateway base URL without a trailing slash. Set VITE_API_BASE_URL in the repo-root .env. */
export const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(
  /\/+$/,
  '',
)

export const CDN_BASE_URL = (import.meta.env.VITE_CDN_BASE_URL ?? '').replace(/\/+$/, '')

/**
 * API paths per module, relative to API_BASE_URL. They match the gateway routes
 * (backend/api-gateway/src/main/resources/application.yml). Services build full paths from these,
 * e.g. `${API_PATHS.booking.bookings}/${id}`.
 */
export const API_PATHS = {
  auth: {
    register: '/auth/register',
    login: '/auth/login',
    refresh: '/auth/refresh',
    logout: '/auth/logout',
    activate: '/auth/activate',
    sso: '/auth/sso',
    ssoStart: '/auth/sso/start',
    ssoRegister: '/auth/sso/register',
  },
  accountProfile: { accounts: '/accounts' },
  pmsSubscription: { pms: '/pms' },
  branch: { branches: '/branches' },
  room: { rooms: '/rooms', search: '/search' },
  booking: { bookings: '/bookings', quotes: '/quotes' },
  discount: { discounts: '/discounts' },
  review: { ratings: '/ratings' },
} as const
