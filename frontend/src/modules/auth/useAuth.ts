import { useCallback, useEffect } from 'react'
import { refreshAccessToken } from '@/shared/http/httpClient'
import { tokenStore } from '@/shared/http/tokenStore'
import { useAppDispatch, useAppSelector } from '@/state/hooks'
import {
  profileCleared,
  profileLoaded,
  restoreFinished,
  sessionExpired,
  type ProviderProfile,
} from '@/state/profileSlice'
import { authService } from './authService'

/** Lets the team open the signed-in pages without a backend. It has no token: API calls fail. */
const DEMO_ID = '00000000-0000-0000-0000-000000000000'
const DEMO_PROFILE: ProviderProfile = {
  providerId: DEMO_ID,
  email: 'demo.provider@example.com',
  displayName: 'Demo Provider',
  companyName: 'Demo Provider',
  phone: '+84912345678',
  countryOfResidence: 'VN',
  address: '18 Vo Nguyen Giap',
  authProvider: 'LOCAL',
}

export function useAuth() {
  const dispatch = useAppDispatch()
  const { profile, restoring, expired } = useAppSelector((state) => state.profile)

  const signInDemo = useCallback(() => dispatch(profileLoaded(DEMO_PROFILE)), [dispatch])
  const isDemo = profile?.providerId === DEMO_ID

  /** Rejects when the server could not end the session; the user then stays signed in. */
  const signOut = useCallback(async () => {
    if (!isDemo) await authService.logout() // the demo has no session to end
    dispatch(profileCleared())
  }, [dispatch, isDemo])

  return {
    isAuthenticated: profile !== null,
    isRestoring: restoring && profile === null,
    sessionExpired: expired,
    profile,
    signInDemo,
    signOut,
  }
}

/** Used once, by the app layout: restores the session on load and watches for its end. */
export function useSessionRestore() {
  const dispatch = useAppDispatch()
  const restoring = useAppSelector((state) => state.profile.restoring)

  const isDemo = useAppSelector((state) => state.profile.profile?.providerId === DEMO_ID)

  useEffect(() => {
    if (isDemo) return // no session, so a 401 does not end one
    return tokenStore.onSessionEnd(() => dispatch(sessionExpired()))
  }, [dispatch, isDemo])

  useEffect(() => {
    if (!restoring) return
    void (async () => {
      try {
        if (await refreshAccessToken()) {
          dispatch(profileLoaded(await authService.currentProfile()))
          return
        }
      } catch {
        tokenStore.clear()
      }
      dispatch(restoreFinished())
    })()
  }, [restoring, dispatch])
}
