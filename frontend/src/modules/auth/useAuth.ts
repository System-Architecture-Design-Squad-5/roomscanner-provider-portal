import { useCallback, useEffect } from 'react'
import { refreshAccessToken } from '@/shared/http/httpClient'
import { tokenStore } from '@/shared/http/tokenStore'
import { useAppDispatch, useAppSelector } from '@/state/hooks'
import {
  profileCleared,
  profileLoaded,
  restoreFinished,
  sessionExpired,
} from '@/state/profileSlice'
import { authService } from './authService'

export function useAuth() {
  const dispatch = useAppDispatch()
  const { profile, restoring, expired } = useAppSelector((state) => state.profile)

  /** Rejects when the server could not end the session; the user then stays signed in. */
  const signOut = useCallback(async () => {
    await authService.logout()
    dispatch(profileCleared())
  }, [dispatch])

  return {
    isAuthenticated: profile !== null,
    isRestoring: restoring && profile === null,
    sessionExpired: expired,
    profile,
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
