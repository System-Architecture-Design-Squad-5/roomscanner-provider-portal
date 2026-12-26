import { API_PATHS } from '@/shared/config/urls'
import { httpClient } from '@/shared/http/httpClient'

export const resetRequestPage = '/auth/forgot-password'
export const resetConfirmPage = '/auth/reset-password'

export interface ResetLink {
  shardNo: number
  token: string
}

type ResetStatus = 'PASSWORD_CHANGED' | 'PASSWORD_CHANGED_UNLOCK_UNCONFIRMED'

export const passwordResetService = {
  request: (email: string) =>
    httpClient.post<void>(API_PATHS.auth.passwordResetRequest, { email }, { anonymous: true }),
  confirm: (link: ResetLink, password: string, repeatPassword: string) =>
    httpClient.post<{ status: ResetStatus }>(
      API_PATHS.auth.passwordResetConfirm,
      { ...link, password, repeatPassword },
      { anonymous: true },
    ),
}
