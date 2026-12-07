import { configureStore } from '@reduxjs/toolkit'
import { profileSlice } from './profileSlice'

/**
 * Global store: the saved provider profile only. Everything else (lists, forms, dialogs) lives in
 * module hooks, not here.
 */
export function createStore() {
  return configureStore({
    reducer: { profile: profileSlice.reducer },
  })
}

export const store = createStore()

export type AppStore = ReturnType<typeof createStore>
export type RootState = ReturnType<AppStore['getState']>
export type AppDispatch = AppStore['dispatch']
