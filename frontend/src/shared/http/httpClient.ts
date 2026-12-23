import { API_BASE_URL, API_PATHS } from '@/shared/config/urls'
import { ApiError, NetworkError, RetryableError, type ApiErrorBody } from './errors'
import { tokenStore } from './tokenStore'

/**
 * The only place that talks to the API Gateway. Module services call these functions; UI
 * components and hooks never call fetch directly.
 *
 * - JSON in and out. `credentials: 'include'` so the HttpOnly refresh cookie is sent.
 * - `Authorization: Bearer <JWE>` from the in-memory token store.
 * - On 401: one refresh through /auth/refresh (shared by all requests waiting at that moment),
 *   then the request is retried once. If the refresh fails the session ends.
 * - 429 / 503 → RetryableError. Other errors → ApiError with the standard error body.
 */

type Method = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
type Query = Record<string, string | number | boolean | null | undefined>

export interface RequestOptions {
  query?: Query
  headers?: Record<string, string>
  signal?: AbortSignal
}

/** Auth endpoints answer 401 for bad credentials; refreshing there would be pointless. */
const NO_REFRESH_PATHS: string[] = [
  API_PATHS.auth.login,
  API_PATHS.auth.register,
  API_PATHS.auth.refresh,
  API_PATHS.auth.logout,
  API_PATHS.auth.sso,
  API_PATHS.auth.ssoStart,
  API_PATHS.auth.ssoRegister,
]

let refreshInFlight: Promise<boolean> | null = null

function buildUrl(path: string, query?: Query): string {
  const url = new URL(API_BASE_URL + path)
  for (const [key, value] of Object.entries(query ?? {})) {
    if (value !== undefined && value !== null) url.searchParams.set(key, String(value))
  }
  return url.toString()
}

async function send(
  method: Method,
  path: string,
  body: unknown,
  options: RequestOptions,
): Promise<Response> {
  const headers: Record<string, string> = { Accept: 'application/json', ...options.headers }
  if (body !== undefined && !(body instanceof FormData))
    headers['Content-Type'] = 'application/json'
  const token = tokenStore.get()
  if (token) headers.Authorization = `Bearer ${token}`

  try {
    return await fetch(buildUrl(path, options.query), {
      method,
      headers,
      body: body === undefined || body instanceof FormData ? body : JSON.stringify(body),
      credentials: 'include',
      signal: options.signal,
    })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error
    throw new NetworkError(error)
  }
}

/** Gets a new access token. Concurrent callers share one request. Resolves false if it failed. */
export function refreshAccessToken(): Promise<boolean> {
  refreshInFlight ??= (async () => {
    try {
      const response = await send('POST', API_PATHS.auth.refresh, undefined, {})
      if (!response.ok) return false
      const { accessToken } = (await response.json()) as { accessToken?: string }
      if (!accessToken) return false
      tokenStore.set(accessToken)
      return true
    } catch {
      return false
    } finally {
      refreshInFlight = null
    }
  })()
  return refreshInFlight
}

/** Waits for a refresh that is under way, so its new cookie is the one the next call sends. */
export async function refreshSettled(): Promise<void> {
  await refreshInFlight
}

async function toError(response: Response): Promise<ApiError> {
  let body: ApiErrorBody | null = null
  try {
    body = ((await response.json()) as { error?: ApiErrorBody }).error ?? null
  } catch {
    // not JSON (e.g. a proxy error page)
  }
  const traceId = response.headers.get('X-Trace-Id')
  if (response.status === 429 || response.status === 503) {
    const retryAfter = Number(response.headers.get('Retry-After'))
    return new RetryableError(
      response.status,
      body,
      traceId,
      Number.isFinite(retryAfter) && retryAfter > 0 ? retryAfter : null,
    )
  }
  return new ApiError(response.status, body, traceId)
}

async function request<T>(
  method: Method,
  path: string,
  body: unknown,
  options: RequestOptions = {},
): Promise<T> {
  let response = await send(method, path, body, options)

  if (response.status === 401 && !NO_REFRESH_PATHS.includes(path)) {
    if (await refreshAccessToken()) {
      response = await send(method, path, body, options)
    } else {
      tokenStore.endSession()
    }
  }

  if (!response.ok) throw await toError(response)
  if (response.status === 204) return undefined as T
  const text = await response.text()
  return (text ? JSON.parse(text) : undefined) as T
}

export const httpClient = {
  get: <T>(path: string, options?: RequestOptions) => request<T>('GET', path, undefined, options),
  post: <T>(path: string, body?: unknown, options?: RequestOptions) =>
    request<T>('POST', path, body, options),
  put: <T>(path: string, body?: unknown, options?: RequestOptions) =>
    request<T>('PUT', path, body, options),
  patch: <T>(path: string, body?: unknown, options?: RequestOptions) =>
    request<T>('PATCH', path, body, options),
  delete: <T = void>(path: string, options?: RequestOptions) =>
    request<T>('DELETE', path, undefined, options),
}
