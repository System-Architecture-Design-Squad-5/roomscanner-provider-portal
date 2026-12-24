import { authService } from './authService'

/**
 * Google sign-in is a full-page redirect, so the page to return to waits in a short-lived cookie.
 * The backend owns state, nonce and PKCE. No token is ever stored.
 */
const COOKIE = 'pp_sso_from'

/** Rejects when the backend cannot start the flow, e.g. Google is not set up. */
export async function startGoogleSignIn(
  from: string | undefined,
  go: (url: string) => void = (url) => window.location.assign(url),
): Promise<void> {
  const { authorizationUrl } = await authService.startSso()
  document.cookie = `${COOKIE}=${encodeURIComponent(from ?? '')}; Max-Age=600; Path=/; SameSite=Lax`
  go(authorizationUrl)
}

/** The page the user came from, once. Only a path inside this app counts. */
export function consumeReturnPath(): string | undefined {
  const raw = document.cookie.split('; ').find((entry) => entry.startsWith(`${COOKIE}=`))
  document.cookie = `${COOKIE}=; Max-Age=0; Path=/; SameSite=Lax`
  if (!raw) return undefined
  const from = decodeURIComponent(raw.slice(COOKIE.length + 1))
  return /^\/(?![/\\])/.test(from) ? from : undefined
}
