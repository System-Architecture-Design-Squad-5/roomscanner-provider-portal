/**
 * Google authorization-code redirect. The `state` value has to survive a full page load, so it is
 * kept in a short-lived cookie together with the page to return to. No token is ever stored.
 */
const COOKIE = 'pp_sso'
const GOOGLE_AUTH_URL = 'https://accounts.google.com/o/oauth2/v2/auth'

export const googleRedirectUri = () => `${window.location.origin}/sso/callback`

/** Returns false when VITE_GOOGLE_CLIENT_ID is not set. */
export function startGoogleSignIn(
  from: string | undefined,
  go: (url: string) => void = (url) => window.location.assign(url),
): boolean {
  const clientId = import.meta.env.VITE_GOOGLE_CLIENT_ID as string | undefined
  if (!clientId || clientId.startsWith('change-me')) return false

  const state = crypto.randomUUID()
  const saved = encodeURIComponent(JSON.stringify({ state, from }))
  document.cookie = `${COOKIE}=${saved}; Max-Age=600; Path=/; SameSite=Lax`

  const query = new URLSearchParams({
    client_id: clientId,
    redirect_uri: googleRedirectUri(),
    response_type: 'code',
    scope: 'openid email profile',
    state,
  })
  go(`${GOOGLE_AUTH_URL}?${query}`)
  return true
}

/** Checks the returned `state` and forgets it. Null means this browser did not start the flow. */
export function consumeSsoState(state: string | null): { from?: string } | null {
  const raw = document.cookie.split('; ').find((entry) => entry.startsWith(`${COOKIE}=`))
  document.cookie = `${COOKIE}=; Max-Age=0; Path=/; SameSite=Lax`
  if (!raw || !state) return null
  try {
    const saved = JSON.parse(decodeURIComponent(raw.slice(COOKIE.length + 1))) as {
      state?: string
      from?: string
    }
    return saved.state === state ? { from: saved.from } : null
  } catch {
    return null
  }
}
