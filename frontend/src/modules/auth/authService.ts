import { API_PATHS } from '@/shared/config/urls'
import { httpClient } from '@/shared/http/httpClient'
import { tokenStore } from '@/shared/http/tokenStore'
import type { ProviderProfile } from '@/state/profileSlice'
import type { SsoSignUp } from './useRegistration'

// TODO(contract): confirm against API contract (#189): field names of the sign-in request.
export interface LoginRequest {
  /** Email, or phone as +<code><number>. */
  identifier: string
  password: string
}

/** POST /auth/register, as implemented by backend #186. Answers 202 with no body. */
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

// TODO(contract): confirm against API contract. Google sign-up (#187) is not implemented yet.
export type SsoRegistrationRequest = { signUpToken: string } & Partial<
  Pick<RegistrationRequest, 'phone' | 'countryOfResidence' | 'companyName' | 'address'>
>

// TODO(contract): confirm against API contract.
const SSO_REGISTER_PATH = `${API_PATHS.auth.sso}/register`

interface TokenResponse {
  accessToken: string
}

// TODO(contract): confirm against API contract (#187). POST /auth/sso answers with a token for a
// complete account, or with what is still missing for a new one.
type SsoResponse = TokenResponse | SsoSignUp

// TODO(contract): confirm against API contract (#192).
const CURRENT_PROFILE_PATH = `${API_PATHS.accountProfile.accounts}/me`

export const authService = {
  register: (body: RegistrationRequest) => httpClient.post<void>(API_PATHS.auth.register, body),

  completeSsoRegistration: (body: SsoRegistrationRequest) =>
    httpClient.post<void>(SSO_REGISTER_PATH, body),

  confirmActivation: (body: ActivationRequest) =>
    httpClient.post<void>(`${API_PATHS.auth.activate}/confirm`, body),

  resendActivation: (email: string) =>
    httpClient.post<void>(`${API_PATHS.auth.activate}/resend`, { email }),

  async login(credentials: LoginRequest): Promise<void> {
    const { accessToken } = await httpClient.post<TokenResponse>(API_PATHS.auth.login, credentials)
    tokenStore.set(accessToken)
  },

  /** Returns the sign-up details when the Google account still has to be completed. */
  async exchangeSsoCode(code: string, redirectUri: string): Promise<SsoSignUp | null> {
    const body = await httpClient.post<SsoResponse>(API_PATHS.auth.sso, { code, redirectUri })
    if (!('accessToken' in body)) return body
    tokenStore.set(body.accessToken)
    return null
  },

  currentProfile: () => httpClient.get<ProviderProfile>(CURRENT_PROFILE_PATH),

  async logout(): Promise<void> {
    try {
      await httpClient.post<void>(API_PATHS.auth.logout)
    } finally {
      tokenStore.clear()
    }
  },
}
