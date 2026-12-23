import { useCallback, useEffect, useRef, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { ApiError } from '@/shared/http/errors'
import { AUTH_ERROR_CODES, toMessage } from './authErrors'
import { authService, type ActivationRequest } from './authService'

export type ActivationState =
  /** Opened without a link, e.g. from the sign-in page. */
  | { status: 'missing' }
  | { status: 'activating' }
  | { status: 'success' }
  /** Invalid, expired or already used: the backend does not say which. */
  | { status: 'invalid' }
  | { status: 'error'; message: string }

function parseFragment(hash: string): ActivationRequest | null {
  const params = new URLSearchParams(hash.slice(1))
  const shard = params.get('shard') ?? ''
  const token = params.get('token')
  return /^\d+$/.test(shard) && token ? { shardNo: Number(shard), token } : null
}

/** Landing page of the emailed link: /auth/activate#shard=…&token=… */
export function useActivation() {
  const { pathname, search, hash } = useLocation()
  const navigate = useNavigate()
  const [state, setState] = useState<ActivationState>({
    status: hash ? 'activating' : 'missing',
  })
  const handled = useRef<string>(undefined)
  const link = useRef<ActivationRequest | null>(null)

  const confirm = useCallback(async () => {
    if (!link.current) return setState({ status: 'invalid' })
    setState({ status: 'activating' })
    try {
      await authService.confirmActivation(link.current)
      setState({ status: 'success' })
    } catch (error) {
      const rejected = error instanceof ApiError && error.code === AUTH_ERROR_CODES.validation
      setState(rejected ? { status: 'invalid' } : { status: 'error', message: toMessage(error) })
    }
  }, [])

  useEffect(() => {
    // The token works once, so each link is sent once (StrictMode runs effects twice).
    if (hash === handled.current) return
    handled.current = hash
    // Opened without a link, or our own clean-up below.
    if (!hash) return
    link.current = parseFragment(hash)
    // Take the token out of the address bar and browser history.
    navigate({ pathname, search }, { replace: true })
    void confirm()
  }, [hash, pathname, search, navigate, confirm])

  return { state, retry: confirm }
}
