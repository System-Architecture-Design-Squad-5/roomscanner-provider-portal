import { createSlice, type PayloadAction } from '@reduxjs/toolkit'

/** The signed-in provider's saved profile. Only auth and account-profile write it. */
export interface ProviderProfile {
  providerId: string
  email: string
  displayName: string
  logoUrl?: string | null
}

export interface ProfileState {
  profile: ProviderProfile | null
  /** True from app load until the refresh cookie has been tried. */
  restoring: boolean
  /** The session ended by itself, so the sign-in page explains why. */
  expired: boolean
}

const initialState: ProfileState = { profile: null, restoring: true, expired: false }

export const profileSlice = createSlice({
  name: 'profile',
  initialState,
  reducers: {
    profileLoaded: (state, action: PayloadAction<ProviderProfile>) => {
      state.profile = action.payload
      state.restoring = false
      state.expired = false
    },
    profileCleared: (state) => {
      state.profile = null
      state.restoring = false
      state.expired = false
    },
    sessionExpired: (state) => {
      state.expired ||= state.profile !== null
      state.profile = null
      state.restoring = false
    },
    /** Restoring found no session. Leaves a profile that a sign-in set meanwhile. */
    restoreFinished: (state) => {
      state.restoring = false
    },
  },
})

export const { profileLoaded, profileCleared, sessionExpired, restoreFinished } =
  profileSlice.actions
