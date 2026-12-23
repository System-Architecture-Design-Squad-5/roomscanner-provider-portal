import { configureStore } from '@reduxjs/toolkit'
import { activeBranchSlice } from './activeBranchSlice'
import { profileSlice } from './profileSlice'

/**
 * Global store for the saved provider profile and the currently selected branch.
 */
export function createStore() {
  return configureStore({
    reducer: {
      profile: profileSlice.reducer,
      activeBranch: activeBranchSlice.reducer,
    },
  })
}

export const store = createStore()

export type AppStore = ReturnType<typeof createStore>
export type RootState = ReturnType<AppStore['getState']>
export type AppDispatch = AppStore['dispatch']
