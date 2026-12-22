import { API_PATHS } from '@/shared/config/urls'
import { httpClient } from '@/shared/http/httpClient'
import type { Room, RoomBranchOption, RoomBooking, RoomFormValues } from '../model/room.types'

interface RoomResponse {
  roomId: string
  branchId: string
  name: string
  roomType: string
  maxOccupancy: number
  totalQuantity: number
  description: string | null
  sizeSqm: number
  bedCount: number
  pricePerNight: {
    amountMinor: number
    currency: string
  }
  availableQuantity?: number
  imageUrls?: string[]
  thumbnailUrl?: string
  premiumPricePerNight?: {
    amountMinor: number
    currency: string
  }
  discountPolicy?: {
    type: string
    value: number
  } | null
  amenities: string[]
  available?: number
  images?: string[]
  premiumDiscount?: number
  relatedBookings?: RoomBooking[]
}

const roomTypeLabels: Record<string, string> = {
  BUNK_BED: 'Bunk Bed',
  SINGLE_TWIN_BED: 'Single/Twin Bed',
  DOUBLE_BED: 'Double Bed',
}

const roomTypeCodes: Record<string, string> = Object.fromEntries(
  Object.entries(roomTypeLabels).map(([code, label]) => [label, code]),
)

const amenityLabels: Record<string, string> = {
  FREE_WIFI: 'Free WiFi',
  KITCHEN: 'Kitchen',
  WASHING_MACHINE: 'Washing Machine',
  PETS_ALLOWED: 'Pets Allowed',
}

const amenityCodes: Record<string, string> = Object.fromEntries(
  Object.entries(amenityLabels).map(([code, label]) => [label, code]),
)

function toDisplayLabel(value: string) {
  return value
    .toLowerCase()
    .split('_')
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(' ')
}

function toRoom(response: RoomResponse, branch: RoomBranchOption): Room {
  const premiumDiscount =
    response.discountPolicy?.type === 'PERCENTAGE'
      ? response.discountPolicy.value
      : response.premiumPricePerNight && response.pricePerNight.amountMinor > 0
        ? Math.round(
            (1 - response.premiumPricePerNight.amountMinor / response.pricePerNight.amountMinor) *
              100,
          )
        : (response.premiumDiscount ?? 0)

  return {
    id: response.roomId,
    branchId: response.branchId,
    country: branch.country,
    name: response.name,
    providerName: branch.providerName,
    location: branch.location,
    type: roomTypeLabels[response.roomType] ?? toDisplayLabel(response.roomType),
    maxOccupancy: response.maxOccupancy,
    available: response.availableQuantity ?? response.available ?? response.totalQuantity,
    quantity: response.totalQuantity,
    price: response.pricePerNight.amountMinor / 100,
    description: response.description ?? '',
    sizeSqm: response.sizeSqm,
    bedCount: response.bedCount,
    images:
      response.imageUrls ??
      response.images ??
      (response.thumbnailUrl ? [response.thumbnailUrl] : []),
    features: response.amenities.map(
      (amenity) => amenityLabels[amenity] ?? toDisplayLabel(amenity),
    ),
    premiumDiscount,
    relatedBookings: response.relatedBookings ?? [],
  }
}

function toRoomRequest(values: Partial<RoomFormValues>) {
  const request: {
    name?: string
    roomType?: string
    maxOccupancy?: number
    totalQuantity?: number
    description?: string
    sizeSqm?: number
    bedCount?: number
    pricePerNight?: { amountMinor: number; currency: string }
    amenities?: string[]
  } = {}

  if (values.name !== undefined) request.name = values.name
  if (values.type !== undefined) request.roomType = roomTypeCodes[values.type] ?? values.type
  if (values.maxOccupancy !== undefined) request.maxOccupancy = values.maxOccupancy
  if (values.quantity !== undefined) request.totalQuantity = values.quantity
  if (values.description !== undefined) request.description = values.description
  if (values.sizeSqm !== undefined) request.sizeSqm = values.sizeSqm
  if (values.bedCount !== undefined) request.bedCount = values.bedCount
  if (values.price !== undefined) {
    request.pricePerNight = {
      amountMinor: Math.round(values.price * 100),
      currency: 'USD',
    }
  }
  if (values.features !== undefined) {
    request.amenities = values.features.map((feature) => amenityCodes[feature] ?? feature)
  }

  return request
}

function roomsUrl(branchId: string) {
  return `${API_PATHS.branch.branches}/${encodeURIComponent(branchId)}/rooms`
}

function roomUrl(roomId: string) {
  return `${API_PATHS.room.rooms}/${encodeURIComponent(roomId)}`
}

export const roomService = {
  list(branch: RoomBranchOption): Promise<Room[]> {
    return httpClient
      .get<RoomResponse[]>(roomsUrl(branch.branchId), {
        query: { country: branch.country },
      })
      .then((rows) => rows.map((room) => toRoom(room, branch)))
  },

  get(roomId: string, branch: RoomBranchOption): Promise<Room> {
    return httpClient
      .get<RoomResponse>(roomUrl(roomId), {
        query: { country: branch.country },
      })
      .then((room) => toRoom(room, branch))
  },

  create(branch: RoomBranchOption, values: RoomFormValues): Promise<Room> {
    return httpClient
      .post<RoomResponse>(roomsUrl(branch.branchId), toRoomRequest(values), {
        query: { country: branch.country },
      })
      .then((room) => toRoom(room, branch))
  },

  update(
    roomId: string,
    branch: RoomBranchOption,
    changes: Partial<RoomFormValues>,
  ): Promise<Room> {
    return httpClient
      .patch<RoomResponse>(roomUrl(roomId), toRoomRequest(changes), {
        query: { country: branch.country },
      })
      .then((room) => toRoom(room, branch))
  },
}
