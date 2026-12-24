import { act, render, screen } from '@testing-library/react'
import { Provider } from 'react-redux'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { profileLoaded } from '@/state/profileSlice'
import { createStore } from '@/state/store'
import { tokenStore } from '@/shared/http/tokenStore'
import { routes } from './routes'
import { ToastProvider } from './ToastProvider'

function renderAt(path: string, store = createStore()) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(
    <Provider store={store}>
      <ToastProvider>
        <RouterProvider router={router} />
      </ToastProvider>
    </Provider>,
  )
  return { router, store }
}

const provider = {
  providerId: 'p-1',
  email: 'p@example.com',
  displayName: 'Hotel A',
}

beforeEach(() => {
  // No refresh cookie: restoring the session fails.
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => new Response(null, { status: 401 })),
  )
})
afterEach(() => vi.unstubAllGlobals())

describe('ProtectedRoute', () => {
  it('sends a signed-out user to /login and remembers the page', async () => {
    const { router } = renderAt('/bookings?status=PENDING')

    expect(screen.getByText(/Restoring your session/)).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/bookings')
    await screen.findByRole('heading', { name: 'Sign in' })
    expect(router.state.location.pathname).toBe('/login')
    expect(router.state.location.state).toEqual({ from: '/bookings?status=PENDING' })
  })

  it('shows the page and navigation to a signed-in user', () => {
    const store = createStore()
    store.dispatch(profileLoaded(provider))

    renderAt('/bookings', store)

    expect(screen.getByRole('heading', { name: 'Bookings' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Main' })).toBeInTheDocument()
  })

  it('signs out everywhere when the HTTP client ends the session', () => {
    const store = createStore()
    store.dispatch(profileLoaded(provider))
    const { router } = renderAt('/branches', store)

    act(() => tokenStore.endSession())

    expect(router.state.location.pathname).toBe('/login')
    expect(screen.getByRole('heading', { name: 'Sign in again' })).toBeInTheDocument()
    expect(screen.getByText(/Your session expired/)).toBeInTheDocument()
  })

  it('restores the session on load and stays on the page', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL) => {
      const body = String(input).endsWith('/auth/refresh') ? { accessToken: 't' } : provider
      return new Response(JSON.stringify(body), { status: 200 })
    })
    vi.stubGlobal('fetch', fetchMock)

    const { router } = renderAt('/branches')

    expect(await screen.findByText('Hotel A')).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/branches')
    tokenStore.clear()
  })
})
