import { useEffect, useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { tokenStore } from '@/shared/http/tokenStore'
import { useAppDispatch } from '@/state/hooks'
import { profileLoaded } from '@/state/profileSlice'
import { toMessage } from './authErrors'
import { authService } from './authService'
import { consumeReturnPath } from './googleSso'

const NOT_COMPLETED = 'Google sign-in was not completed. Please start again.'

/** Handles /sso/callback?code=…&state=… */
export function useSsoCallback() {
  const [params] = useSearchParams()
  const navigate = useNavigate()
  const dispatch = useAppDispatch()
  const [error, setError] = useState<string>()
  const started = useRef(false)

  useEffect(() => {
    // Both the code and the state work once.
    if (started.current) return
    started.current = true

    void (async () => {
      const from = consumeReturnPath()
      const state = params.get('state')
      const code = params.get('code')
      if (!state || !code) return setError(NOT_COMPLETED)
      try {
        const signUp = await authService.exchangeSsoCode(code, state)
        if (signUp) return navigate('/register', { replace: true, state: { sso: signUp } })
        dispatch(profileLoaded(await authService.currentProfile()))
        navigate(from ?? '/bookings', { replace: true })
      } catch (failure) {
        tokenStore.clear()
        setError(toMessage(failure))
      }
    })()
  }, [params, navigate, dispatch])

  return { error }
}
