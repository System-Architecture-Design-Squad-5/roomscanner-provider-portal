import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { act, StrictMode } from 'react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ActivatePage } from '@/pages/ActivatePage'

const LINK = '/auth/activate#shard=1&token=abc_DEF-123'

function renderAt(entry: string) {
  const router = createMemoryRouter([{ path: '/auth/activate', element: <ActivatePage /> }], {
    initialEntries: [entry],
  })
  render(
    <StrictMode>
      <RouterProvider router={router} />
    </StrictMode>,
  )
  return router
}

function mockFetch(...statuses: number[]) {
  const fetchMock = vi.fn<typeof fetch>(async () => {
    const status = statuses.shift() ?? 204
    const body =
      status === 400
        ? JSON.stringify({ error: { code: 'VALIDATION_ERROR', httpStatus: 400 } })
        : null
    return new Response(body, { status })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

const heading = (name: string) => screen.findByRole('heading', { name })

afterEach(() => vi.unstubAllGlobals())

describe('activation link', () => {
  it('confirms once, removes the token from the address and offers sign-in', async () => {
    const fetchMock = mockFetch(204)

    const router = renderAt(LINK)

    expect(await heading('Account activated')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledOnce()
    expect(fetchMock.mock.calls[0][0]).toBe('http://localhost:8080/auth/activate/confirm')
    expect(JSON.parse(fetchMock.mock.calls[0][1]?.body as string)).toEqual({
      shardNo: 1,
      token: 'abc_DEF-123',
    })
    expect(router.state.location.hash).toBe('')
    expect(screen.getByRole('link', { name: 'Go to sign in' })).toHaveAttribute('href', '/login')
  })

  it('explains an invalid, expired or used link', async () => {
    mockFetch(400)

    renderAt(LINK)

    expect(await heading('Activation link not valid')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Send a new link' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Go to sign in' })).toBeInTheDocument()
  })

  it.each(['/auth/activate#shard=x&token=a', '/auth/activate#shard=1'])(
    'rejects %s without calling the backend',
    async (entry) => {
      const fetchMock = mockFetch()

      renderAt(entry)

      expect(await heading('Activation link not valid')).toBeInTheDocument()
      expect(fetchMock).not.toHaveBeenCalled()
    },
  )

  it('sends a new link to someone who has none', async () => {
    const fetchMock = mockFetch(202)
    renderAt('/auth/activate')
    expect(await heading('Activate your account')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Send a new link' }))
    expect(screen.getByText('Email is required')).toBeInTheDocument()
    expect(fetchMock).not.toHaveBeenCalled()

    await userEvent.type(screen.getByLabelText('Email'), 'P@Example.com')
    await userEvent.click(screen.getByRole('button', { name: 'Send a new link' }))

    expect(await screen.findByText(/a new link is on its way/)).toBeInTheDocument()
    expect(fetchMock.mock.calls[0][0]).toBe('http://localhost:8080/auth/activate/resend')
    expect(JSON.parse(fetchMock.mock.calls[0][1]?.body as string)).toEqual({
      email: 'p@example.com',
    })
  })

  it('checks the same link again when it is opened a second time', async () => {
    const fetchMock = mockFetch(204, 400)
    const router = renderAt(LINK)
    await heading('Account activated')

    await act(() => router.navigate(LINK))

    expect(await heading('Activation link not valid')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledTimes(2)
  })

  it('can retry when the service is unavailable', async () => {
    mockFetch(503, 204)
    renderAt(LINK)
    await heading('Activation not completed')

    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await heading('Account activated')).toBeInTheDocument()
  })
})
