import { API_PATHS } from '@/shared/config/urls'
import { httpClient } from '@/shared/http/httpClient'

/** What each service's temporary GET <base>/ping returns (backend web/PingController). */
export interface PingResponse {
  service: string
  port: string
  providerId: string | null
  traceId: string | null
  time: string
}

/** Services reachable through the gateway. event-notification-service has no REST route. */
export const PING_TARGETS = [
  { service: 'account-service', path: `${API_PATHS.accountProfile.accounts}/ping` },
  { service: 'catalogue-search-service', path: `${API_PATHS.branch.branches}/ping` },
  { service: 'booking-payment-service', path: `${API_PATHS.booking.bookings}/ping` },
  { service: 'pricing-discount-service', path: `${API_PATHS.discount.discounts}/ping` },
  { service: 'pms-subscription-service', path: `${API_PATHS.pmsSubscription.pms}/ping` },
] as const

export const statusService = {
  ping: (path: string) => httpClient.get<PingResponse>(path),
}
