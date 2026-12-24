import { createSlice, type PayloadAction } from '@reduxjs/toolkit'
import type { BranchCountry } from '@/modules/branch/model/branch.types'

export interface ActiveBranchSelection {
  id: string
  country: BranchCountry
  name: string
  city: string
}

interface ActiveBranchState {
  selection: ActiveBranchSelection | null
}

const initialState: ActiveBranchState = { selection: null }

export const activeBranchSlice = createSlice({
  name: 'activeBranch',
  initialState,
  reducers: {
    activeBranchSelected: (state, action: PayloadAction<ActiveBranchSelection>) => {
      state.selection = action.payload
    },
    activeBranchCleared: (state) => {
      state.selection = null
    },
  },
})

export const { activeBranchSelected, activeBranchCleared } = activeBranchSlice.actions
