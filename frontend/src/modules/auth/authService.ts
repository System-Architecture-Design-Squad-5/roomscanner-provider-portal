import { API_PATHS } from '@/shared/config/urls'
import { httpClient } from '@/shared/http/httpClient'
import { tokenStore } from '@/shared/http/tokenStore'

// TODO(PP-LOGIN, PP-REG): request and response shapes follow account-service once it exists.

export interface LoginRequest {
  email: string
  password: string
}

interface TokenResponse {
  accessToken: string
}

export const authService = {
  async login(credentials: LoginRequest): Promise<void> {
    const { accessToken } = await httpClient.post<TokenResponse>(API_PATHS.auth.login, credentials)
    tokenStore.set(accessToken)
  },

  async logout(): Promise<void> {
    try {
      await httpClient.post<void>(API_PATHS.auth.logout)
    } finally {
      tokenStore.clear()
    }
  },
}
