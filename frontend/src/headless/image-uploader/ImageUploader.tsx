import { useRef, type ReactNode } from 'react'
import { Button } from '@/headless/button'
import './imageUploader.css'
import { useImageUploader, type UseImageUploaderOptions } from './useImageUploader'

export interface ImageUploaderProps extends UseImageUploaderOptions {
  /** Names the image, e.g. "Company logo". */
  label: string
  /** The saved image. It stays until an upload succeeds. */
  currentImageUrl?: string | null
  uploadLabel?: string
  successMessage?: string
  /** Shown when there is no image. */
  placeholder?: ReactNode
  className?: string
}

const formatSize = (bytes: number) =>
  bytes < 1024 * 1024
    ? `${Math.max(1, Math.round(bytes / 1024))} KB`
    : `${(bytes / (1024 * 1024)).toFixed(1)} MB`

/** Default UI for useImageUploader. Build your own markup on the hook if this does not fit. */
export function ImageUploader({
  label,
  currentImageUrl,
  uploadLabel = 'Save image',
  successMessage = 'Image saved.',
  placeholder = 'No image',
  className,
  ...options
}: ImageUploaderProps) {
  const { file, previewUrl, status, error, accept, select, upload, reset } =
    useImageUploader(options)
  const input = useRef<HTMLInputElement>(null)
  const shown = previewUrl ?? currentImageUrl
  const uploading = status === 'uploading'

  return (
    <div className={['uploader', className].filter(Boolean).join(' ')}>
      <div className="uploader__preview">
        {shown ? (
          <img
            className="uploader__image"
            src={shown}
            alt={previewUrl ? `Preview of new ${label}` : label}
          />
        ) : (
          <div className="uploader__image uploader__image--empty">{placeholder}</div>
        )}
        {file && (
          <p>
            {file.name} · {formatSize(file.size)}
          </p>
        )}
        {error && !file && <p>Current image (unchanged)</p>}
      </div>
      <input
        ref={input}
        type="file"
        hidden
        aria-label={`${label} file`}
        accept={accept.join(',')}
        onChange={(event) => {
          const next = event.target.files?.[0]
          if (next) select(next)
          event.target.value = '' // the same file can be picked again
        }}
      />
      <div aria-live="polite">
        {status === 'selected' && <p className="uploader__note">Preview only. Not saved yet.</p>}
        {status === 'uploaded' && <p className="uploader__note">{successMessage}</p>}
      </div>
      {error && (
        <p className="uploader__error" role="alert">
          {error}
        </p>
      )}
      {file && (
        <Button onPress={upload} loading={uploading} loadingText="Uploading…">
          {status === 'failed' ? 'Try again' : uploadLabel}
        </Button>
      )}
      <Button
        variant={error && !file ? 'primary' : 'secondary'}
        disabled={uploading}
        onPress={() => input.current?.click()}
      >
        {file || error ? 'Choose another' : 'Choose image'}
      </Button>
      {file && !uploading && (
        <Button variant="secondary" onPress={reset}>
          Cancel
        </Button>
      )}
    </div>
  )
}
