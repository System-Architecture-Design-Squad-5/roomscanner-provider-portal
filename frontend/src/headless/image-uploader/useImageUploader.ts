import { useCallback, useEffect, useRef, useState } from 'react'

export interface UseImageUploaderOptions {
  /** Sends the chosen file. A rejected promise keeps the file so it can be tried again. */
  onUpload: (file: File) => Promise<unknown>
  /** Allowed MIME types. */
  accept?: string[]
  maxBytes?: number
  /** Turns an upload failure into a message for the user. */
  getErrorMessage?: (error: unknown) => string
}

export type ImageUploaderStatus = 'idle' | 'selected' | 'uploading' | 'uploaded' | 'failed'

const DEFAULT_ACCEPT = ['image/png', 'image/jpeg']
const DEFAULT_MAX_BYTES = 5 * 1024 * 1024
const TYPE_NAMES: Record<string, string> = { 'image/png': 'PNG', 'image/jpeg': 'JPG' }

/**
 * Headless image uploader behaviour: choose, validate type and size, preview, upload, retry.
 * It knows nothing about what the image is for.
 */
export function useImageUploader({
  onUpload,
  accept = DEFAULT_ACCEPT,
  maxBytes = DEFAULT_MAX_BYTES,
  getErrorMessage = () => 'Upload failed. Please try again.',
}: UseImageUploaderOptions) {
  const [chosen, setChosen] = useState<{ file: File; url: string } | null>(null)
  const file = chosen?.file ?? null
  const previewUrl = chosen?.url
  const [status, setStatus] = useState<ImageUploaderStatus>('idle')
  const [error, setError] = useState<string>()
  const busy = useRef(false)

  // Releases the preview when it is replaced, cleared or the component goes away.
  useEffect(() => {
    if (!previewUrl) return
    return () => URL.revokeObjectURL(previewUrl)
  }, [previewUrl])

  const reset = useCallback(() => {
    setChosen(null)
    setStatus('idle')
    setError(undefined)
  }, [])

  const select = (next: File) => {
    if (busy.current) return
    if (!accept.includes(next.type) || next.size > maxBytes) {
      const types = accept.map((type) => TYPE_NAMES[type] ?? type).join(' or ')
      const size = Math.round((maxBytes / (1024 * 1024)) * 10) / 10
      reset()
      setError(`That file can't be used. Choose a ${types} image under ${size} MB.`)
      return
    }
    setChosen({ file: next, url: URL.createObjectURL(next) })
    setStatus('selected')
    setError(undefined)
  }

  /** Also the retry after a failure. */
  const upload = async () => {
    if (!file || busy.current) return
    busy.current = true
    setStatus('uploading')
    setError(undefined)
    try {
      await onUpload(file)
      setChosen(null)
      setStatus('uploaded')
    } catch (failure) {
      setStatus('failed')
      setError(getErrorMessage(failure))
    } finally {
      busy.current = false
    }
  }

  return { file, previewUrl, status, error, accept, select, upload, reset }
}
