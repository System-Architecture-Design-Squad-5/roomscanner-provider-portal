/**
 * Holds the access token (JWE) in memory only. Never put it in localStorage or sessionStorage:
 * after a page reload the app gets a new one from /auth/refresh (HttpOnly refresh cookie).
 */
let accessToken: string | null = null
const sessionEndListeners = new Set<() => void>()

export const tokenStore = {
  get: (): string | null => accessToken,
  set: (token: string | null): void => {
    accessToken = token
  },
  clear: (): void => {
    accessToken = null
  },
  /** Called when the session cannot be refreshed (refresh token missing or expired). */
  onSessionEnd: (listener: () => void): (() => void) => {
    sessionEndListeners.add(listener)
    return () => sessionEndListeners.delete(listener)
  },
  endSession: (): void => {
    accessToken = null
    sessionEndListeners.forEach((listener) => listener())
  },
}
