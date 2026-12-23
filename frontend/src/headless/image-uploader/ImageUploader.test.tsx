import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { ImageUploader } from '.'

const image = (name = 'photo.png', size = 2048) =>
  new File([new Uint8Array(size)], name, { type: 'image/png' })

function renderUploader(onUpload = vi.fn((_files: File[]) => Promise.resolve())) {
  render(
    <>
      <label htmlFor="photos">Photos</label>
      <ImageUploader inputId="photos" maxImage={2} maxFileSize={4096} onUpload={onUpload} />
    </>,
  )
  const user = userEvent.setup({ applyAccept: false })
  const choose = (...files: File[]) => user.upload(screen.getByLabelText('Photos'), files)
  return { user, choose, onUpload }
}

beforeEach(() => {
  URL.createObjectURL = vi.fn(() => 'blob:preview')
  URL.revokeObjectURL = vi.fn()
})
afterEach(() => vi.restoreAllMocks())

describe('ImageUploader', () => {
  it('previews selected images without uploading them', async () => {
    const { choose, onUpload } = renderUploader()

    await choose(image())

    expect(screen.getByRole('img', { name: 'Preview 1' })).toHaveAttribute('src', 'blob:preview')
    expect(screen.getByText('1 / 2 images selected')).toBeInTheDocument()
    expect(onUpload).not.toHaveBeenCalled()
  })

  it.each([
    ['a non-image file', new File(['x'], 'notes.txt', { type: 'text/plain' })],
    ['a file that is too large', image('large.png', 4097)],
  ])('rejects %s', async (_description, file) => {
    const { choose } = renderUploader()

    await choose(file)

    expect(
      screen.getByText(/Only image files are allowed|exceeds the maximum file size/),
    ).toBeInTheDocument()
    expect(screen.queryByRole('img')).not.toBeInTheDocument()
  })

  it('limits the number of selected images', async () => {
    const { choose } = renderUploader()

    await choose(image('one.png'), image('two.png'), image('three.png'))

    expect(screen.getAllByRole('img')).toHaveLength(2)
    expect(screen.getByText('You can only upload up to 2 images.')).toBeInTheDocument()
  })

  it('uploads the selected files', async () => {
    const { user, choose, onUpload } = renderUploader()
    const file = image()
    await choose(file)

    await user.click(screen.getByRole('button', { name: 'Upload Images' }))

    expect(onUpload).toHaveBeenCalledWith([file])
  })

  it('keeps selected files after an upload failure so they can be retried', async () => {
    const onUpload = vi
      .fn((_files: File[]) => Promise.resolve())
      .mockRejectedValueOnce(new Error('offline'))
    const { user, choose } = renderUploader(onUpload)
    await choose(image())

    await user.click(screen.getByRole('button', { name: 'Upload Images' }))

    expect(await screen.findByText('Upload failed. Please try again.')).toBeInTheDocument()
    expect(screen.getByRole('img', { name: 'Preview 1' })).toBeInTheDocument()
  })

  it('removes a selected image and releases its preview URL', async () => {
    const { user, choose } = renderUploader()
    await choose(image())

    await user.click(screen.getByRole('button', { name: 'X' }))

    expect(screen.queryByRole('img')).not.toBeInTheDocument()
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:preview')
  })
})
