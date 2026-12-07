import { render, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { StatusPage } from './StatusPage'

const fetchMock = vi.fn<typeof fetch>()

beforeEach(() => vi.stubGlobal('fetch', fetchMock))
afterEach(() => {
  vi.unstubAllGlobals()
  fetchMock.mockReset()
})

describe('StatusPage', () => {
  it('shows each service as up or down', async () => {
    fetchMock.mockImplementation(async (input) => {
      const url = String(input)
      if (url.endsWith('/bookings/ping')) {
        return new Response(
          JSON.stringify({ error: { code: 'SERVICE_UNAVAILABLE', httpStatus: 503 } }),
          { status: 503 },
        )
      }
      return new Response(
        JSON.stringify({ service: 'x', port: '8081', providerId: null, traceId: 't-1', time: '' }),
        { status: 200 },
      )
    })

    render(<StatusPage />)

    const bookingRow = (await screen.findByText('booking-payment-service')).closest('tr')!
    expect(
      await within(bookingRow).findByText('DOWN (503 SERVICE_UNAVAILABLE)'),
    ).toBeInTheDocument()
    const accountRow = screen.getByText('account-service').closest('tr')!
    expect(await within(accountRow).findByText('UP')).toBeInTheDocument()
    expect(within(accountRow).getByText('8081')).toBeInTheDocument()
    expect(fetchMock).toHaveBeenCalledTimes(5)
  })
})
