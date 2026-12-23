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

// TODO(PP-LOGIN): remove with signInStub once account-service can sign in (#189).
const STUB_PROFILE: ProviderProfile = {
  providerId: '00000000-0000-0000-0000-000000000000',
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

  const signInStub = useCallback(() => dispatch(profileLoaded(STUB_PROFILE)), [dispatch])
  const signOut = useCallback(async () => {
    try {
      await authService.logout()
    } catch {
      // Signing out locally must work even when the server cannot be reached.
    }
    tokenStore.clear()
    dispatch(profileCleared())
  }, [dispatch])

  return {
    isAuthenticated: profile !== null,
    isRestoring: restoring && profile === null,
    sessionExpired: expired,
    profile,
    signInStub,
    signOut,
  }
}

/** Used once, by the app layout: restores the session on load and watches for its end. */
export function useSessionRestore() {
  const dispatch = useAppDispatch()
  const restoring = useAppSelector((state) => state.profile.restoring)

  useEffect(() => tokenStore.onSessionEnd(() => dispatch(sessionExpired())), [dispatch])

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
