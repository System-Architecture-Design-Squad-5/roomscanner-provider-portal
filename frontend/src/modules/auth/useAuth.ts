import { useCallback, useEffect } from 'react'
import { useAppDispatch, useAppSelector } from '@/state/hooks'
import { profileCleared, profileLoaded, type ProviderProfile } from '@/state/profileSlice'
import { tokenStore } from '@/shared/http/tokenStore'

/**
 * STUB until account-service issues tokens (PP-LOGIN). "Signed in" means a profile is in the store.
 * The real version will log in through authService, load the profile and, on page load, restore
 * the session with /auth/refresh.
 */
const STUB_PROFILE: ProviderProfile = {
  providerId: '00000000-0000-0000-0000-000000000000',
  email: 'demo.provider@example.com',
  displayName: 'Demo Provider',
}

export function useAuth() {
  const dispatch = useAppDispatch()
  const profile = useAppSelector((state) => state.profile.profile)

  // When the HTTP client cannot refresh the token, sign out everywhere.
  useEffect(() => tokenStore.onSessionEnd(() => dispatch(profileCleared())), [dispatch])

  const signInStub = useCallback(() => dispatch(profileLoaded(STUB_PROFILE)), [dispatch])
  const signOut = useCallback(() => {
    tokenStore.clear()
    dispatch(profileCleared())
  }, [dispatch])

  return { isAuthenticated: profile !== null, profile, signInStub, signOut }
}
