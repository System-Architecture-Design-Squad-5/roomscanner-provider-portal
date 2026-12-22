import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ImageUploader } from '.'

const png = (name = 'logo.png', size = 2048) =>
  new File([new Uint8Array(size)], name, { type: 'image/png' })

function renderUploader(onUpload = vi.fn(() => Promise.resolve())) {
  render(<ImageUploader label="Logo" currentImageUrl="/old.png" onUpload={onUpload} />)
  const user = userEvent.setup({ applyAccept: false })
  const choose = (file: File) => user.upload(screen.getByLabelText('Logo file'), file)
  return { user, choose, onUpload }
}

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => 'blob:preview')
  URL.revokeObjectURL = vi.fn()
})
afterEach(() => vi.restoreAllMocks())

describe('ImageUploader', () => {
  it('previews the chosen file without uploading it', async () => {
    const { choose, onUpload } = renderUploader()

    await choose(png())

    expect(screen.getByRole('img')).toHaveAttribute('src', 'blob:preview')
    expect(screen.getByText('logo.png · 2 KB')).toBeInTheDocument()
    expect(screen.getByText('Preview only. Not saved yet.')).toBeInTheDocument()
    expect(onUpload).not.toHaveBeenCalled()
  })

  it.each([
    ['a wrong type', new File(['x'], 'a.gif', { type: 'image/gif' })],
    ['a file that is too large', png('big.png', 5 * 1024 * 1024 + 1)],
  ])('refuses %s and keeps the current image', async (_name, file) => {
    const { choose } = renderUploader()

    await choose(file)

    expect(screen.getByRole('alert')).toHaveTextContent('Choose a PNG or JPG image under 5 MB')
    expect(screen.getByRole('img')).toHaveAttribute('src', '/old.png')
    expect(screen.queryByRole('button', { name: 'Save image' })).not.toBeInTheDocument()
  })

  it('uploads and releases the preview', async () => {
    const { user, choose, onUpload } = renderUploader()
    const file = png()
    await choose(file)

    await user.click(screen.getByRole('button', { name: 'Save image' }))

    expect(onUpload).toHaveBeenCalledWith(file)
    expect(await screen.findByText('Image saved.')).toBeInTheDocument()
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:preview')
  })

  it('keeps the file after a failure and retries it', async () => {
    const onUpload = vi.fn(() => Promise.resolve())
    onUpload.mockRejectedValueOnce(new Error('offline'))
    const { user, choose } = renderUploader(onUpload)
    await choose(png())

    await user.click(screen.getByRole('button', { name: 'Save image' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Upload failed')
    expect(screen.getByRole('img')).toHaveAttribute('src', 'blob:preview')

    await user.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByText('Image saved.')).toBeInTheDocument()
    expect(onUpload).toHaveBeenCalledTimes(2)
  })

  it('can cancel a selection', async () => {
    const { user, choose } = renderUploader()
    await choose(png())

    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(screen.getByRole('img')).toHaveAttribute('src', '/old.png')
  })
})
