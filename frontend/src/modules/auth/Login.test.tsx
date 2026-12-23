import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Provider } from 'react-redux'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { routes } from '@/app/routes'
import { tokenStore } from '@/shared/http/tokenStore'
import { createStore } from '@/state/store'

const profile = { providerId: 'p-1', email: 'p@example.com', displayName: 'Hotel A' }

type Reply = { status: number; body?: unknown; headers?: Record<string, string> }

/** Answers by path; /auth/refresh has no cookie unless a test says otherwise. */
function mockApi(replies: Record<string, Reply> = {}) {
  const all: Record<string, Reply> = {
    '/auth/refresh': { status: 401 },
    '/auth/login': { status: 200, body: { accessToken: 'jwe' } },
    '/accounts/me': { status: 200, body: profile },
    '/auth/logout': { status: 204 },
    ...replies,
  }
  const fetchMock = vi.fn<typeof fetch>(async (input) => {
    const reply = all[new URL(String(input)).pathname] ?? { status: 404 }
    const body = reply.body === undefined ? null : JSON.stringify(reply.body)
    return new Response(body, { status: reply.status, headers: reply.headers })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function renderAt(entry: string | { pathname: string; state: unknown }) {
  const router = createMemoryRouter(routes, { initialEntries: [entry] })
  const store = createStore()
  render(
    <Provider store={store}>
      <RouterProvider router={router} />
    </Provider>,
  )
  return { router, store }
}

const calls = (fetchMock: ReturnType<typeof mockApi>, path: string) =>
  fetchMock.mock.calls.filter(([url]) => new URL(String(url)).pathname === path)

async function signIn(identifier = 'P@Example.com') {
  await userEvent.type(screen.getByLabelText('Email or international phone'), identifier)
  await userEvent.type(screen.getByLabelText('Password'), 'Provider42!')
  await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
}

const failure = (status: number, code: string) => ({
  status,
  body: { error: { code, httpStatus: status } },
})

afterEach(() => {
  vi.unstubAllGlobals()
  vi.unstubAllEnvs()
  tokenStore.clear()
})

describe('sign-in', () => {
  it('signs in and returns to the page the user came from', async () => {
    const fetchMock = mockApi()
    const { router, store } = renderAt({ pathname: '/login', state: { from: '/rooms' } })

    await signIn()

    await vi.waitFor(() => expect(router.state.location.pathname).toBe('/rooms'))
    expect(store.getState().profile.profile).toEqual(profile)
    expect(tokenStore.get()).toBe('jwe')
    expect(JSON.parse(calls(fetchMock, '/auth/login')[0][1]?.body as string)).toEqual({
      identifier: 'p@example.com',
      password: 'Provider42!',
    })
    expect(localStorage).toHaveLength(0)
    expect(sessionStorage).toHaveLength(0)
  })

  it('sends a phone number in the registration format and defaults to /bookings', async () => {
    const fetchMock = mockApi()
    const { router } = renderAt('/login')

    await signIn('+84 912 345 678')

    await vi.waitFor(() => expect(router.state.location.pathname).toBe('/bookings'))
    const body = JSON.parse(calls(fetchMock, '/auth/login')[0][1]?.body as string)
    expect(body.identifier).toBe('+84912345678')
  })

  it('validates before sending and focuses the first error', async () => {
    const fetchMock = mockApi()
    renderAt('/login')

    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(screen.getByText('Email or phone is required')).toBeInTheDocument()
    expect(screen.getByText('Password is required')).toBeInTheDocument()
    expect(screen.getByLabelText('Email or international phone')).toHaveFocus()
    expect(calls(fetchMock, '/auth/login')).toHaveLength(0)
  })

  it.each([
    ['wrong credentials', failure(401, 'UNAUTHORIZED'), /Incorrect email, phone or password/],
    ['activation required', failure(403, 'ACTIVATION_REQUIRED'), /Activation required/],
    [
      'service unavailable',
      { status: 503, headers: { 'Retry-After': '20' } },
      /temporarily unavailable.*in 20 seconds/,
    ],
  ])('shows %s', async (_name, reply, message) => {
    mockApi({ '/auth/login': reply })
    renderAt('/login')

    await signIn()

    expect(await screen.findByRole('alert')).toHaveTextContent(message)
  })

  it('offers to try again when the service is unavailable', async () => {
    mockApi({ '/auth/login': { status: 503 } })
    renderAt('/login')

    await signIn()

    expect(await screen.findByRole('button', { name: 'Try again' })).toBeEnabled()
  })

  it('blocks sign-in while locked, until another account is typed', async () => {
    mockApi({
      '/auth/login': { ...failure(429, 'ACCOUNT_LOCKED'), headers: { 'Retry-After': '900' } },
    })
    renderAt('/login')

    await signIn()

    expect(await screen.findByRole('alert')).toHaveTextContent('Try again in 15 minutes')
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeDisabled()

    await userEvent.type(screen.getByLabelText('Email or international phone'), 'x')

    expect(screen.getByRole('button', { name: 'Sign in' })).toBeEnabled()
  })

  it('logs out through the service and clears token and profile', async () => {
    const fetchMock = mockApi()
    const { router, store } = renderAt('/login')
    await signIn()

    await userEvent.click(await screen.findByRole('button', { name: 'Sign out' }))

    await vi.waitFor(() => expect(router.state.location.pathname).toBe('/login'))
    expect(calls(fetchMock, '/auth/logout')).toHaveLength(1)
    expect(tokenStore.get()).toBeNull()
    expect(store.getState().profile.profile).toBeNull()
    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument()
  })
})

describe('Google sign-in', () => {
  const startFlow = async () => {
    const { startGoogleSignIn } = await import('./googleSso')
    vi.stubEnv('VITE_GOOGLE_CLIENT_ID', 'client-1')
    let url = ''
    startGoogleSignIn('/rooms', (next) => (url = next))
    return new URL(url)
  }

  it('redirects to Google with the callback address and a state value', async () => {
    const url = await startFlow()

    expect(url.origin).toBe('https://accounts.google.com')
    expect(url.searchParams.get('redirect_uri')).toBe(`${window.location.origin}/sso/callback`)
    expect(url.searchParams.get('state')).toBeTruthy()
  })

  it('says so when no client id is configured', async () => {
    vi.stubEnv('VITE_GOOGLE_CLIENT_ID', '')
    mockApi()
    renderAt('/login')

    await userEvent.click(screen.getByRole('button', { name: 'Continue with Google' }))

    expect(screen.getByRole('alert')).toHaveTextContent('not set up')
  })

  it('exchanges the code and returns to the remembered page', async () => {
    const state = (await startFlow()).searchParams.get('state')
    mockApi({ '/auth/sso': { status: 200, body: { accessToken: 'jwe' } } })

    const { router } = renderAt(`/sso/callback?code=abc&state=${state}`)

    await vi.waitFor(() => expect(router.state.location.pathname).toBe('/rooms'))
  })

  it('asks a new account for its missing details', async () => {
    const state = (await startFlow()).searchParams.get('state')
    mockApi({
      '/auth/sso': { status: 200, body: { signUpToken: 's', email: 'g@example.com' } },
    })

    renderAt(`/sso/callback?code=abc&state=${state}`)

    expect(
      await screen.findByRole('heading', { name: 'Complete your profile' }),
    ).toBeInTheDocument()
  })

  it.each(['?code=abc&state=forged', '?error=access_denied', ''])(
    'rejects the callback %s without calling the backend',
    async (query) => {
      await startFlow()
      const fetchMock = mockApi()

      renderAt(`/sso/callback${query}`)

      expect(await screen.findByRole('alert')).toHaveTextContent('not completed')
      expect(screen.getByRole('link', { name: 'Back to sign in' })).toBeInTheDocument()
      expect(calls(fetchMock, '/auth/sso')).toHaveLength(0)
    },
  )
})
