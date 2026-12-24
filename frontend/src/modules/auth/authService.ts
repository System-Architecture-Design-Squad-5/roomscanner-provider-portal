import { accountProfileService } from '@/modules/account-profile/accountProfileService'
import { API_PATHS } from '@/shared/config/urls'
import { ApiError } from '@/shared/http/errors'
import { httpClient, refreshSettled } from '@/shared/http/httpClient'
import { tokenStore } from '@/shared/http/tokenStore'
import type { SsoSignUp } from './useRegistration'

export interface LoginRequest {
  /** Email, or phone as +<code><number>. */
  identifier: string
  password: string
}

/** POST /auth/register. Answers 202 with no body. */
export interface RegistrationRequest {
  email: string
  phone: string
  countryOfResidence: string
  companyName: string
  address: string
  password: string
  repeatPassword: string
}

/** POST /auth/activate/confirm; both values come from the fragment of the emailed link. */
export interface ActivationRequest {
  shardNo: number
  token: string
}

/** POST /auth/sso/register: the fields Google does not supply. */
export type SsoRegistrationRequest = { signUpToken: string } & Partial<
  Pick<RegistrationRequest, 'phone' | 'countryOfResidence' | 'companyName' | 'address'>
>

interface TokenResponse {
  accessToken: string
}

/** POST /auth/sso: a token for a known account, or what a new account still has to supply. */
type SsoResponse = TokenResponse | SsoSignUp

export const authService = {
  register: (body: RegistrationRequest) => httpClient.post<void>(API_PATHS.auth.register, body),

  /** Creates the Google account and signs it in. */
  async completeSsoRegistration(body: SsoRegistrationRequest): Promise<void> {
    const { accessToken } = await httpClient.post<TokenResponse>(API_PATHS.auth.ssoRegister, body)
    tokenStore.set(accessToken)
  },

  confirmActivation: (body: ActivationRequest) =>
    httpClient.post<void>(`${API_PATHS.auth.activate}/confirm`, body),

  resendActivation: (email: string) =>
    httpClient.post<void>(`${API_PATHS.auth.activate}/resend`, { email }),

  async login(credentials: LoginRequest): Promise<void> {
    const { accessToken } = await httpClient.post<TokenResponse>(API_PATHS.auth.login, credentials)
    tokenStore.set(accessToken)
  },

  /** The backend creates the Google address and ties the attempt to this browser with a cookie. */
  startSso: () => httpClient.post<{ authorizationUrl: string }>(API_PATHS.auth.ssoStart),

  /** Returns the sign-up details when the Google account still has to be completed. */
  async exchangeSsoCode(code: string, state: string): Promise<SsoSignUp | null> {
    const body = await httpClient.post<SsoResponse>(API_PATHS.auth.sso, { code, state })
    if (!('accessToken' in body)) return body
    tokenStore.set(body.accessToken)
    return null
  },

  currentProfile: () => accountProfileService.getProfile(),

  /** Rejects when the server could not end the session: it is still open, so the token stays. */
  async logout(): Promise<void> {
    await refreshSettled()
    try {
      await httpClient.post<void>(API_PATHS.auth.logout)
    } catch (error) {
      // 401: there was no session left to end.
      if (!(error instanceof ApiError && error.status === 401)) throw error
    }
    tokenStore.clear()
  },
}
