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
}

const initialState: ProfileState = { profile: null }

export const profileSlice = createSlice({
  name: 'profile',
  initialState,
  reducers: {
    profileLoaded: (state, action: PayloadAction<ProviderProfile>) => {
      state.profile = action.payload
    },
    profileCleared: (state) => {
      state.profile = null
    },
  },
})

export const { profileLoaded, profileCleared } = profileSlice.actions
