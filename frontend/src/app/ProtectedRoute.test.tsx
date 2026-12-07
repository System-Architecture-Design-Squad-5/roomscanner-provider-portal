import { act, render, screen } from '@testing-library/react'
import { Provider } from 'react-redux'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { describe, expect, it } from 'vitest'
import { profileLoaded } from '@/state/profileSlice'
import { createStore } from '@/state/store'
import { tokenStore } from '@/shared/http/tokenStore'
import { routes } from './routes'

function renderAt(path: string, store = createStore()) {
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(
    <Provider store={store}>
      <RouterProvider router={router} />
    </Provider>,
  )
  return { router, store }
}

const provider = {
  providerId: 'p-1',
  email: 'p@example.com',
  displayName: 'Hotel A',
}

describe('ProtectedRoute', () => {
  it('sends a signed-out user to /login and remembers the page', () => {
    const { router } = renderAt('/bookings?status=PENDING')

    expect(router.state.location.pathname).toBe('/login')
    expect(router.state.location.state).toEqual({ from: '/bookings?status=PENDING' })
    expect(screen.getByRole('heading', { name: 'Sign in' })).toBeInTheDocument()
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
  })
})
