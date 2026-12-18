export interface RoomBooking {
  id: number
  status: string
}

export interface Room {
  id: number
  name: string
  providerName: string
  location: string
  type: string
  available: number
  quantity: number
  price: number
  images: string[]
  features: string[]
  premiumDiscount: number
  relatedBookings: RoomBooking[]
}

export type RoomFormValues = Pick<
  Room,
  | 'name'
  | 'providerName'
  | 'location'
  | 'type'
  | 'quantity'
  | 'price'
  | 'images'
  | 'features'
  | 'premiumDiscount'
>

export interface RoomBranchOption {
  name: string
  providerName: string
  location: string
}

export type RoomDialog =
  | { type: 'details'; roomId: number }
  | { type: 'create' }
  | { type: 'edit'; roomId: number }
  | { type: 'delete'; roomId: number }
  | null
