import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Provider } from 'react-redux'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ProfilePage } from '@/pages/ProfilePage'
import { profileLoaded, type ProviderProfile } from '@/state/profileSlice'
import { createStore } from '@/state/store'

const provider: ProviderProfile = {
  providerId: 'p-1',
  email: 'p@example.com',
  displayName: 'Coral House',
  companyName: 'Coral House',
  phone: '+84912345678',
  countryOfResidence: 'VN',
  address: '18 Vo Nguyen Giap',
  logoUrl: 'https://cdn.example.com/old.png',
  authProvider: 'LOCAL',
}

type Reply = { status: number; body?: unknown }

/** One queue of replies per "METHOD /path"; the last one repeats. */
function mockApi(replies: Record<string, Reply[]> = {}, current = provider) {
  const all: Record<string, Reply[]> = {
    'GET /accounts/me': [{ status: 200, body: current }],
    ...replies,
  }
  const fetchMock = vi.fn<typeof fetch>(async (input, init) => {
    const queue = all[`${init?.method} ${new URL(String(input)).pathname}`]
    const reply = (queue?.length > 1 ? queue.shift() : queue?.[0]) ?? { status: 404 }
    const body = reply.body === undefined ? null : JSON.stringify(reply.body)
    return new Response(body, { status: reply.status })
  })
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

function renderProfile(stored = provider) {
  const store = createStore()
  store.dispatch(profileLoaded(stored))
  render(
    <Provider store={store}>
      <ProfilePage />
    </Provider>,
  )
  return store
}

const sent = (fetchMock: ReturnType<typeof mockApi>, method: string) =>
  fetchMock.mock.calls.filter(([, init]) => init?.method === method)

const openForm = async () =>
  userEvent.click(await screen.findByRole('button', { name: 'Edit profile' }))

async function retype(label: string, value: string) {
  await userEvent.clear(screen.getByLabelText(label))
  await userEvent.type(screen.getByLabelText(label), value)
}

const save = () => userEvent.click(screen.getByRole('button', { name: 'Save changes' }))

const chooseLogo = () =>
  userEvent.upload(
    screen.getByLabelText('Company logo file'),
    new File(['x'], 'logo.png', { type: 'image/png' }),
  )

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => 'blob:preview')
  URL.revokeObjectURL = vi.fn()
})
afterEach(() => vi.unstubAllGlobals())

describe('profile', () => {
  it('shows the values saved on the server', async () => {
    mockApi({}, { ...provider, address: '1 New Street' })
    renderProfile()

    expect(await screen.findByText('1 New Street')).toBeInTheDocument()
    expect(screen.getByText('Vietnam')).toBeInTheDocument()
  })

  it('keeps the stored values and offers a reload when loading fails', async () => {
    mockApi({
      'GET /accounts/me': [{ status: 503 }, { status: 200, body: provider }],
    })
    renderProfile()

    expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't refresh your profile")
    expect(screen.getByText('Coral House')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Reload' }))

    await vi.waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
  })

  it('saves only the changed fields and shows the saved values', async () => {
    const updated = { ...provider, companyName: 'Coral Hotel', phone: '+6591234567' }
    const fetchMock = mockApi({ 'PATCH /accounts/me': [{ status: 200, body: updated }] })
    const store = renderProfile()
    await openForm()

    await retype('Company name', ' Coral Hotel ')
    await retype('Phone', '+65 9123 4567')
    expect(screen.getByText('You have unsaved changes')).toBeInTheDocument()
    expect(screen.getByText('Saved value: Coral House')).toBeInTheDocument()
    await save()

    expect(await screen.findByText('Profile saved')).toBeInTheDocument()
    expect(screen.getByText('Coral Hotel')).toBeInTheDocument()
    expect(store.getState().profile.profile).toEqual(updated)
    expect(JSON.parse(sent(fetchMock, 'PATCH')[0][1]?.body as string)).toEqual({
      companyName: 'Coral Hotel',
      phone: '+6591234567',
    })
  })

  it('rejects invalid input without losing what was typed', async () => {
    const fetchMock = mockApi()
    renderProfile()
    await openForm()

    await retype('Phone', '12345')
    await save()

    expect(screen.getByLabelText('Phone')).toHaveValue('12345')
    expect(screen.getByLabelText('Phone')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText('Phone')).toHaveFocus()
    expect(sent(fetchMock, 'PATCH')).toHaveLength(0)
  })

  it('keeps the edits when saving fails and lets the user try again', async () => {
    mockApi({
      'PATCH /accounts/me': [
        { status: 503 },
        { status: 200, body: { ...provider, address: '2 Road' } },
      ],
    })
    renderProfile()
    await openForm()
    await retype('Address', '2 Road')

    await save()

    expect(await screen.findByRole('alert')).toHaveTextContent('Your edits are still here')
    expect(screen.getByLabelText('Address')).toHaveValue('2 Road')

    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByText('Profile saved')).toBeInTheDocument()
  })

  it('puts a server error next to its field', async () => {
    mockApi({
      'PATCH /accounts/me': [
        {
          status: 409,
          body: {
            error: {
              code: 'STATE_CONFLICT',
              httpStatus: 409,
              details: [{ field: 'email', issue: 'Already registered.' }],
            },
          },
        },
      ],
    })
    renderProfile()
    await openForm()
    await retype('Email', 'taken@example.com')

    await save()

    expect(await screen.findByText('This email is already registered')).toBeInTheDocument()
  })

  it('discards edits', async () => {
    mockApi()
    renderProfile()
    await openForm()
    await retype('Address', 'Elsewhere')

    await userEvent.click(screen.getByRole('button', { name: 'Discard' }))

    expect(screen.getByText('18 Vo Nguyen Giap')).toBeInTheDocument()
  })

  it('offers a Google account no email or password change', async () => {
    const google = { ...provider, authProvider: 'GOOGLE' as const }
    mockApi({}, google)
    renderProfile(google)
    await openForm()

    expect(screen.queryByLabelText('Email')).not.toBeInTheDocument()
    expect(screen.queryByLabelText(/password/i)).not.toBeInTheDocument()
  })
})

describe('logo', () => {
  it('uploads the chosen file and shows the new logo', async () => {
    const fetchMock = mockApi({
      'PUT /accounts/me/logo': [
        { status: 200, body: { logoUrl: 'https://cdn.example.com/n.png' } },
      ],
    })
    const store = renderProfile()
    await screen.findByRole('button', { name: 'Edit profile' })
    expect(screen.getByRole('img', { name: 'Saved company logo' })).toHaveAttribute(
      'src',
      provider.logoUrl,
    )

    await chooseLogo()
    await userEvent.click(screen.getByRole('button', { name: 'Upload Images' }))

    await vi.waitFor(() =>
      expect(store.getState().profile.profile?.logoUrl).toBe('https://cdn.example.com/n.png'),
    )
    expect(screen.getByRole('img', { name: 'Saved company logo' })).toHaveAttribute(
      'src',
      'https://cdn.example.com/n.png',
    )
    expect(sent(fetchMock, 'PUT')[0][1]?.body).toBeInstanceOf(FormData)
  })

  it('keeps the old logo and the typed values when the upload fails', async () => {
    mockApi({ 'PUT /accounts/me/logo': [{ status: 500 }] })
    const store = renderProfile()
    await openForm()
    await retype('Address', 'Typed but not saved')

    await chooseLogo()
    await userEvent.click(screen.getByRole('button', { name: 'Upload Images' }))

    expect(await screen.findByText('Upload failed. Please try again.')).toBeInTheDocument()
    expect(store.getState().profile.profile?.logoUrl).toBe(provider.logoUrl)
    expect(screen.getByLabelText('Address')).toHaveValue('Typed but not saved')
  })
})
