import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Provider } from 'react-redux'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { RegisterPage } from '@/pages/RegisterPage'
import { tokenStore } from '@/shared/http/tokenStore'
import { createStore } from '@/state/store'
import type { SsoSignUp } from './useRegistration'

function renderPage(sso?: SsoSignUp) {
  const router = createMemoryRouter(
    [
      { path: '/register', element: <RegisterPage /> },
      { path: '/login', element: <h1>Sign in</h1> },
      { path: '/bookings', element: <h1>Bookings</h1> },
    ],
    { initialEntries: [{ pathname: '/register', state: sso ? { sso } : null }] },
  )
  render(
    <Provider store={createStore()}>
      <RouterProvider router={router} />
    </Provider>,
  )
}

function mockFetch(status: number, body?: unknown, headers?: Record<string, string>) {
  const fetchMock = vi.fn<typeof fetch>(async () => {
    const text = body === undefined ? null : JSON.stringify(body)
    return new Response(text, { status, headers })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

const sentBody = (fetchMock: ReturnType<typeof mockFetch>, call = 0) =>
  JSON.parse(fetchMock.mock.calls[call][1]?.body as string) as Record<string, string>

async function fillDetails() {
  await userEvent.type(screen.getByLabelText('Phone'), '+84 912 345 678')
  await userEvent.selectOptions(screen.getByLabelText('Country of residence'), 'VN')
  await userEvent.type(screen.getByLabelText('Company name'), ' Coral House ')
  await userEvent.type(screen.getByLabelText('Address'), '18 Vo Nguyen Giap')
}

async function fillForm() {
  await userEvent.type(screen.getByLabelText('Email'), 'Hello@Example.com')
  await fillDetails()
  await userEvent.type(screen.getByLabelText('Password'), 'Provider42!')
  await userEvent.type(screen.getByLabelText('Repeat password'), 'Provider42!')
}

const submit = () => userEvent.click(screen.getByRole('button', { name: 'Create account' }))

afterEach(() => {
  vi.unstubAllGlobals()
  tokenStore.clear()
})

describe('registration', () => {
  it('asks for exactly the seven local fields', () => {
    renderPage()

    const labels = [...document.querySelectorAll('form label')].map((l) => l.textContent)
    expect(labels).toEqual([
      'Email',
      'Phone',
      'Country of residence',
      'Company name',
      'Address',
      'Password',
      'Repeat password',
    ])
  })

  it('shows every validation message, focuses the first and sends nothing', async () => {
    const fetchMock = mockFetch(202)
    renderPage()

    await submit()

    expect(screen.getByText('Email is required')).toBeInTheDocument()
    expect(screen.getByText('Country of residence is required')).toBeInTheDocument()
    expect(screen.getByText('Repeat your password')).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toHaveFocus()
    expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText('Email')).toHaveAccessibleDescription('Email is required')
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('sends normalized values and shows the activation-pending screen', async () => {
    const fetchMock = mockFetch(202)
    renderPage()

    await fillForm()
    await submit()

    expect(await screen.findByRole('heading', { name: 'Check your email' })).toHaveFocus()
    expect(screen.getByText('hello@example.com')).toBeInTheDocument()
    expect(fetchMock.mock.calls[0][0]).toBe('http://localhost:8080/auth/register')
    expect(sentBody(fetchMock)).toEqual({
      email: 'hello@example.com',
      phone: '+84912345678',
      countryOfResidence: 'VN',
      companyName: 'Coral House',
      address: '18 Vo Nguyen Giap',
      password: 'Provider42!',
      repeatPassword: 'Provider42!',
    })
  })

  it('resends the activation email', async () => {
    const fetchMock = mockFetch(202)
    renderPage()
    await fillForm()
    await submit()

    await userEvent.click(await screen.findByRole('button', { name: 'Resend email' }))

    expect(await screen.findByText(/a new link is on its way/)).toBeInTheDocument()
    expect(fetchMock.mock.calls[1][0]).toBe('http://localhost:8080/auth/activate/resend')
    expect(sentBody(fetchMock, 1)).toEqual({ email: 'hello@example.com' })
  })

  it('puts a duplicate email next to the field and keeps the typed values', async () => {
    mockFetch(409, {
      error: {
        code: 'STATE_CONFLICT',
        httpStatus: 409,
        message: 'A provider account already uses this email.',
        details: [{ field: 'email', issue: 'Already registered.' }],
      },
    })
    renderPage()

    await fillForm()
    await submit()

    const email = screen.getByLabelText('Email')
    expect(await screen.findByText('This email is already registered')).toBeInTheDocument()
    expect(email).toHaveAccessibleDescription('This email is already registered')
    expect(email).toHaveFocus()
    expect(email).toHaveValue('Hello@Example.com')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('shows the backend issue next to the field it rejects', async () => {
    mockFetch(400, {
      error: {
        code: 'VALIDATION_ERROR',
        httpStatus: 400,
        details: [{ field: 'phone', issue: 'Use + followed by a valid calling code.' }],
      },
    })
    renderPage()

    await fillForm()
    await submit()

    expect(await screen.findByText('Use + followed by a valid calling code.')).toBeInTheDocument()
  })

  it.each([
    [503, 'in 30 seconds', { 'Retry-After': '30' }],
    [429, 'in a moment', undefined],
  ])('asks to try again after a %i', async (status, wait, headers) => {
    mockFetch(status, undefined, headers)
    renderPage()

    await fillForm()
    await submit()

    expect(await screen.findByRole('alert')).toHaveTextContent(wait)
  })

  it('reports an unreachable server', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(() => Promise.reject(new TypeError('Failed to fetch'))),
    )
    renderPage()

    await fillForm()
    await submit()

    expect(await screen.findByRole('alert')).toHaveTextContent('Cannot reach the server')
  })
})

describe('Google sign-up', () => {
  const sso = { signUpToken: 'sso-1', email: 'g@example.com' }

  it('asks only for the missing details, without email or password', async () => {
    const fetchMock = mockFetch(200, { accessToken: 'jwe', providerId: 'p-1' })
    renderPage(sso)
    const form = document.querySelector('form')!

    expect(screen.getByRole('heading', { name: 'Complete your profile' })).toBeInTheDocument()
    expect(within(form).queryByLabelText('Email')).not.toBeInTheDocument()
    expect(within(form).queryByLabelText('Password')).not.toBeInTheDocument()

    await fillDetails()
    await userEvent.click(screen.getByRole('button', { name: 'Finish registration' }))

    expect(await screen.findByRole('heading', { name: 'Bookings' })).toBeInTheDocument()
    expect(tokenStore.get()).toBe('jwe')
    expect(fetchMock.mock.calls[0][0]).toBe('http://localhost:8080/auth/sso/register')
    expect(sentBody(fetchMock)).toEqual({
      signUpToken: 'sso-1',
      phone: '+84912345678',
      countryOfResidence: 'VN',
      companyName: 'Coral House',
      address: '18 Vo Nguyen Giap',
    })
  })

  it('does not offer the form again when only the profile could not be loaded', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(async (url: string) =>
        url.endsWith('/auth/sso/register')
          ? new Response(JSON.stringify({ accessToken: 'jwe' }))
          : new Response(null, { status: 503 }),
      ),
    )
    renderPage(sso)

    await fillDetails()
    await userEvent.click(screen.getByRole('button', { name: 'Finish registration' }))

    expect(
      await screen.findByRole('heading', { name: 'Registration complete' }),
    ).toBeInTheDocument()
    expect(tokenStore.get()).toBeNull()
  })

  it('follows the list of missing fields', () => {
    renderPage({ ...sso, missingFields: ['phone'] })

    expect(document.querySelectorAll('form label')).toHaveLength(1)
    expect(screen.getByLabelText('Phone')).toBeInTheDocument()
  })
})
