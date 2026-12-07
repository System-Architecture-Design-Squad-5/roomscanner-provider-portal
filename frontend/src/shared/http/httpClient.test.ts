import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, RetryableError } from './errors'
import { httpClient } from './httpClient'
import { tokenStore } from './tokenStore'

const json = (status: number, body: unknown, headers: Record<string, string> = {}) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json', ...headers },
  })

const fetchMock = vi.fn<typeof fetch>()

const authHeader = (call: number) =>
  ((fetchMock.mock.calls[call][1]?.headers ?? {}) as Record<string, string>).Authorization

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock)
  tokenStore.set('old-token')
})

afterEach(() => {
  vi.unstubAllGlobals()
  fetchMock.mockReset()
  tokenStore.clear()
})

describe('httpClient', () => {
  it('sends the access token and the refresh cookie', async () => {
    fetchMock.mockResolvedValueOnce(json(200, { ok: true }))

    await expect(httpClient.get('/bookings', { query: { page: 2 } })).resolves.toEqual({ ok: true })

    const [url, init] = fetchMock.mock.calls[0]
    expect(url).toBe('http://localhost:8080/bookings?page=2')
    expect(init?.credentials).toBe('include')
    expect(authHeader(0)).toBe('Bearer old-token')
  })

  it('on 401 refreshes once and retries with the new token', async () => {
    fetchMock
      .mockResolvedValueOnce(json(401, { error: { code: 'UNAUTHORIZED', httpStatus: 401 } }))
      .mockResolvedValueOnce(json(200, { accessToken: 'new-token' }))
      .mockResolvedValueOnce(json(200, [{ id: 'b1' }]))

    await expect(httpClient.get('/bookings')).resolves.toEqual([{ id: 'b1' }])

    expect(fetchMock).toHaveBeenCalledTimes(3)
    expect(fetchMock.mock.calls[1][0]).toBe('http://localhost:8080/auth/refresh')
    expect(fetchMock.mock.calls[1][1]?.method).toBe('POST')
    expect(authHeader(2)).toBe('Bearer new-token')
    expect(tokenStore.get()).toBe('new-token')
  })

  it('shares one refresh between requests that get 401 at the same time', async () => {
    fetchMock.mockImplementation(async (input, init) => {
      const url = String(input)
      if (url.endsWith('/auth/refresh')) return json(200, { accessToken: 'new-token' })
      const auth = ((init?.headers ?? {}) as Record<string, string>).Authorization
      return auth === 'Bearer new-token' ? json(200, { url }) : json(401, {})
    })

    await Promise.all([httpClient.get('/bookings'), httpClient.get('/branches')])

    const refreshCalls = fetchMock.mock.calls.filter(([u]) => String(u).endsWith('/auth/refresh'))
    expect(refreshCalls).toHaveLength(1)
  })

  it('ends the session when the refresh fails', async () => {
    const onEnd = vi.fn()
    const unsubscribe = tokenStore.onSessionEnd(onEnd)
    fetchMock
      .mockResolvedValueOnce(json(401, { error: { code: 'UNAUTHORIZED', httpStatus: 401 } }))
      .mockResolvedValueOnce(json(401, { error: { code: 'UNAUTHORIZED', httpStatus: 401 } }))

    await expect(httpClient.get('/bookings')).rejects.toMatchObject({ status: 401 })

    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(tokenStore.get()).toBeNull()
    expect(onEnd).toHaveBeenCalledOnce()
    unsubscribe()
  })

  it('does not refresh when login itself answers 401', async () => {
    fetchMock.mockResolvedValueOnce(
      json(401, { error: { code: 'INVALID_CREDENTIALS', httpStatus: 401 } }),
    )

    await expect(httpClient.post('/auth/login', { email: 'a@b.c' })).rejects.toMatchObject({
      code: 'INVALID_CREDENTIALS',
    })
    expect(fetchMock).toHaveBeenCalledOnce()
  })

  it('turns 429 into a RetryableError with Retry-After', async () => {
    fetchMock.mockResolvedValueOnce(
      json(429, { error: { code: 'RATE_LIMITED', httpStatus: 429 } }, { 'Retry-After': '40' }),
    )

    const error = await httpClient.get('/bookings').catch((e: unknown) => e)

    expect(error).toBeInstanceOf(RetryableError)
    expect((error as RetryableError).retryAfterSeconds).toBe(40)
  })

  it('reads the standard error body', async () => {
    fetchMock.mockResolvedValueOnce(
      json(
        400,
        {
          error: {
            code: 'VALIDATION_ERROR',
            httpStatus: 400,
            message: 'Invalid input',
            details: [{ field: 'name', issue: 'must not be blank' }],
          },
        },
        { 'X-Trace-Id': 'trace-1' },
      ),
    )

    const error = (await httpClient.post('/branches', {}).catch((e: unknown) => e)) as ApiError

    expect(error).toBeInstanceOf(ApiError)
    expect(error).not.toBeInstanceOf(RetryableError)
    expect(error.code).toBe('VALIDATION_ERROR')
    expect(error.message).toBe('Invalid input')
    expect(error.details).toEqual([{ field: 'name', issue: 'must not be blank' }])
    expect(error.traceId).toBe('trace-1')
  })
})
