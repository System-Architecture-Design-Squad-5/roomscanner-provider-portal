import type { BranchCountry } from '@/modules/branch/model/branch.types'

export interface RoomBooking {
  id: number
  status: string
}

export interface Room {
  id: string
  branchId: string
  country: BranchCountry
  name: string
  providerName: string
  location: string
  type: string
  maxOccupancy: number
  available: number
  quantity: number
  price: number
  description: string
  sizeSqm: number
  bedCount: number
  images: string[]
  features: string[]
  premiumDiscount: number
  relatedBookings: RoomBooking[]
}

export type RoomFormValues = Pick<
  Room,
  | 'branchId'
  | 'name'
  | 'providerName'
  | 'location'
  | 'type'
  | 'maxOccupancy'
  | 'quantity'
  | 'price'
  | 'description'
  | 'sizeSqm'
  | 'bedCount'
  | 'images'
  | 'features'
  | 'premiumDiscount'
>

export interface RoomBranchOption {
  branchId: string
  country: BranchCountry
  name: string
  providerName: string
  location: string
}

export type RoomDialog =
  | { type: 'details'; roomId: string }
  | { type: 'create' }
  | { type: 'edit'; roomId: string }
  | { type: 'delete'; roomId: string }
  | null
