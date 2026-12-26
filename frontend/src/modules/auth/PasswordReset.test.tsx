import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { StrictMode } from 'react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, expect, it, vi } from 'vitest'
import { tokenStore } from '@/shared/http/tokenStore'
import { PasswordResetConfirm, PasswordResetRequest } from './PasswordReset'
import { resetConfirmPage, resetRequestPage } from './passwordResetService'

const token = `pr1_${'a'.repeat(43)}`
const link = `${resetConfirmPage}#shard=1&token=${token}`

function renderAt(path: string) {
  const router = createMemoryRouter(
    [
      { path: resetRequestPage, element: <PasswordResetRequest /> },
      { path: resetConfirmPage, element: <PasswordResetConfirm /> },
    ],
    { initialEntries: [path] },
  )
  render(
    <StrictMode>
      <RouterProvider router={router} />
    </StrictMode>,
  )
  return router
}

function mockFetch(status: number, body: object | null = null) {
  const fetch = vi.fn<typeof globalThis.fetch>(
    async () => new Response(body ? JSON.stringify(body) : null, { status }),
  )
  vi.stubGlobal('fetch', fetch)
  return fetch
}

async function submitPassword(repeatPassword = 'NewPassword42!') {
  const user = userEvent.setup()
  await user.type(screen.getByLabelText('New password', { exact: true }), 'NewPassword42!')
  await user.type(screen.getByLabelText('Repeat new password'), repeatPassword)
  await user.click(screen.getByRole('button', { name: 'Set new password' }))
}

afterEach(() => {
  tokenStore.clear()
  vi.unstubAllGlobals()
})

it('requests reset without session credentials and does not confirm account eligibility', async () => {
  const fetch = mockFetch(202)
  tokenStore.set('existing-session-fixture')
  renderAt(resetRequestPage)

  const user = userEvent.setup()
  await user.type(screen.getByLabelText('Registered email'), 'provider@example.test')
  await user.click(screen.getByRole('button', { name: 'Send reset link' }))

  expect(await screen.findByRole('status')).toHaveTextContent('If that email belongs')
  expect(fetch).toHaveBeenCalledOnce()
  const [url, options] = fetch.mock.calls[0]
  expect(url).toBe('http://localhost:8080/auth/password-reset/request')
  expect(JSON.parse(options?.body as string)).toEqual({ email: 'provider@example.test' })
  expect(options?.credentials).toBe('omit')
  expect(new Headers(options?.headers).has('Authorization')).toBe(false)
})

it('removes the token from the URL before submitting and reports an unconfirmed unlock', async () => {
  const fetch = mockFetch(200, { status: 'PASSWORD_CHANGED_UNLOCK_UNCONFIRMED' })
  const router = renderAt(link)

  expect(router.state.location.hash).toBe('')
  expect(fetch).not.toHaveBeenCalled()
  await submitPassword()

  expect(await screen.findByRole('status')).toHaveTextContent('sign-in may stay locked')
  expect(screen.queryByRole('button', { name: 'Set new password' })).not.toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Back to sign in' })).toHaveAttribute('href', '/login')
  expect(fetch).toHaveBeenCalledOnce()
  const [url, options] = fetch.mock.calls[0]
  expect(url).toBe('http://localhost:8080/auth/password-reset/confirm')
  expect(JSON.parse(options?.body as string)).toEqual({
    shardNo: 1,
    token,
    password: 'NewPassword42!',
    repeatPassword: 'NewPassword42!',
  })
  expect(options?.credentials).toBe('omit')
  expect(tokenStore.get()).toBeNull()
})

it('puts the mismatch error next to the repeated password', async () => {
  mockFetch(400, {
    error: {
      code: 'VALIDATION_ERROR',
      httpStatus: 400,
      details: [{ field: 'repeatPassword', issue: 'Repeat the password exactly.' }],
    },
  })
  renderAt(link)
  await submitPassword('Different42!')

  expect(await screen.findByText('Repeat the password exactly.')).toBeInTheDocument()
  expect(screen.getByLabelText('Repeat new password')).toHaveAttribute('aria-invalid', 'true')
})

it('offers a new link when the backend rejects a used or expired link', async () => {
  mockFetch(400, { error: { code: 'VALIDATION_ERROR', httpStatus: 400 } })
  renderAt(link)
  await submitPassword()

  expect(await screen.findByRole('alert')).toHaveTextContent('no longer usable')
  expect(screen.getByRole('link', { name: 'Request a new reset link' })).toHaveAttribute(
    'href',
    resetRequestPage,
  )
})

it('does not submit a malformed link', () => {
  const fetch = mockFetch(400)
  const router = renderAt(`${resetConfirmPage}#shard=9&token=${token}`)

  expect(router.state.location.hash).toBe('')
  expect(screen.getByRole('alert')).toHaveTextContent('no longer usable')
  expect(fetch).not.toHaveBeenCalled()
})
