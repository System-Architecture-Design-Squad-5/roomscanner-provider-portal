import { useEffect, useState } from 'react'
import type { Room, RoomBranchOption, RoomDialog, RoomFormValues } from '../model/room.types'

const initialRooms: Room[] = [
  {
    id: 1,
    name: 'Ocean Suite',
    providerName: 'Coral Bay Resort',
    location: 'Da Nang',
    type: 'Double Bed',
    available: 8,
    quantity: 8,
    price: 125,
    images: ["https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcTAGFUaQo4pksGkvkNJm5R09xzmF4gmFewNWm9ww_xj9D7GeU3ee1TYJN8&s=10", "https://images.pexels.com/photos/34496701/pexels-photo-34496701.jpeg?cs=srgb&dl=pexels-chrislyn-dsouza-424969149-34496701.jpg&fm=jpg", "https://www.xotels.com/wp-content/uploads/2022/07/Double-Room-Type-XOTELS.webp", "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcT-yv9zRkUSna3p8p8E2ObI7HsaMuzFRDbHV7Ar-fupj9yc6Z4XbcOo_IY&s=10", "https://www.tgrhotel.com/_astro/room-guest-bed.BAhZJiTb_ZkhjrM.webp"],
    features: ['Free WiFi', 'Kitchen', 'Washing Machine'],
    premiumDiscount: 10,
    relatedBookings: [
      { id: 1842, status: 'Pending' },
      { id: 1840, status: 'Confirmed' },
    ],
  },
  {
    id: 2,
    name: 'Garden Twin',
    providerName: 'Coral Bay Resort',
    location: 'Da Nang',
    type: 'Single/Twin Bed',
    available: 5,
    quantity: 10,
    price: 78,
    images: [],
    features: ['Free WiFi', 'Kitchen', 'Washing Machine'],
    premiumDiscount: 10,
    relatedBookings: [
      { id: 1842, status: 'Pending' },
      { id: 1840, status: 'Confirmed' },
    ],
  },
  {
    id: 3,
    name: 'Harbour Double',
    providerName: 'Old Town Hotel',
    location: 'Hoi An',
    type: 'Double Bed',
    available: 6,
    quantity: 12,
    price: 96,
    images: [],
    features: ['Free WiFi', 'Kitchen', 'Washing Machine'],
    premiumDiscount: 10,
    relatedBookings: [
      { id: 1842, status: 'Pending' },
      { id: 1840, status: 'Confirmed' },
    ],
  },
  {
    id: 4,
    name: 'Loft Bunk',
    providerName: 'Old Town Hotel',
    location: 'Hoi An',
    type: 'Bunk Bed',
    available: 4,
    quantity: 100,
    price: 42,
    images: [],
    features: ['Free WiFi', 'Kitchen', 'Washing Machine'],
    premiumDiscount: 10,
    relatedBookings: [
      { id: 1842, status: 'Pending' },
      { id: 1840, status: 'Confirmed' },
    ],
  },
  {
    id: 5,
    name: 'Courtyard Twin',
    providerName: 'Coral Bay Resort',
    location: 'Da Nang',
    type: 'Single/Twin Bed',
    available: 7,
    quantity: 20,
    price: 75,
    images: [],
    features: ['Free WiFi', 'Kitchen', 'Washing Machine'],
    premiumDiscount: 10,
    relatedBookings: [
      { id: 1842, status: 'Pending' },
      { id: 1840, status: 'Confirmed' },
    ],
  },
  {
    id: 6,
    name: 'Sunset Suite',
    providerName: 'Coral Bay Resort',
    location: 'Da Nang',
    type: 'Double Bed',
    available: 3,
    quantity: 30,
    price: 140,
    images: [],
    features: ['Free WiFi', 'Kitchen', 'Washing Machine'],
    premiumDiscount: 10,
    relatedBookings: [
      { id: 1842, status: 'Pending' },
      { id: 1840, status: 'Confirmed' },
    ],
  },
]

const roomBranches: RoomBranchOption[] = [
  { name: 'Coral Bay', providerName: 'Coral Bay Resort', location: 'Da Nang' },
  { name: 'Old Town', providerName: 'Old Town Hotel', location: 'Hoi An' },
]

const newRoomDraft: RoomFormValues = {
  name: '',
  providerName: roomBranches[0].providerName,
  location: roomBranches[0].location,
  type: 'Bunk Bed',
  quantity: 1,
  price: 90,
  images: [],
  features: [],
  premiumDiscount: 0,
}

function getFormValues(room: Room): RoomFormValues {
  return {
    name: room.name,
    providerName: room.providerName,
    location: room.location,
    type: room.type,
    quantity: room.quantity,
    price: room.price,
    images: room.images,
    features: [...room.features],
    premiumDiscount: room.premiumDiscount,
  }
}

function useRooms() {
  const [rooms, setRooms] = useState(initialRooms)
  const [dialog, setDialog] = useState<RoomDialog>(null)
  const [draft, setDraft] = useState<RoomFormValues | null>(null)
  const [formError, setFormError] = useState('')
  const [clearPhotos, setClearPhotos] = useState(false)

  const selectedRoom =
    dialog && 'roomId' in dialog
      ? rooms.find((room) => room.id === dialog.roomId) ?? null
      : null
  const activeRoom = selectedRoom
    ? {
        ...selectedRoom,
        relatedBookings: [...selectedRoom.relatedBookings].sort(
          (a, b) => Number(b.status === 'Pending') - Number(a.status === 'Pending'),
        ),
      }
    : null

  useEffect(() => {
    if (!dialog || dialog.type === 'delete') return

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') {
        setDialog(null)
        setDraft(null)
        setFormError('')
        setClearPhotos(false)
      }
    }

    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [dialog])

  function closeModal() {
    setDialog(null)
    setDraft(null)
    setFormError('')
    setClearPhotos(false)
  }

  function openAddRoom() {
    setDraft({ ...newRoomDraft, features: [], images: [] })
    setFormError('')
    setClearPhotos(false)
    setDialog({ type: 'create' })
  }

  function openDetails(roomId: number) {
    setDraft(null)
    setDialog({ type: 'details', roomId })
  }

  function openEdit(roomId: number) {
    const room = rooms.find((item) => item.id === roomId)
    if (!room) throw new Error(`Room ${roomId} was not found.`)

    setDraft(getFormValues(room))
    setFormError('')
    setClearPhotos(false)
    setDialog({ type: 'edit', roomId })
  }

  function requestDelete(roomId: number) {
    setDialog({ type: 'delete', roomId })
  }

  function cancelDelete() {
    setDialog((current) =>
      current?.type === 'delete'
        ? { type: 'details', roomId: current.roomId }
        : current,
    )
  }

  function updateDraft(changes: Partial<RoomFormValues>) {
    setDraft((current) => (current ? { ...current, ...changes } : current))
    setFormError('')
  }

  function selectBranch(providerName: string) {
    const branch = roomBranches.find((item) => item.providerName === providerName)
    if (!branch) throw new Error(`Branch ${providerName} was not found.`)

    updateDraft({
      providerName: branch.providerName,
      location: branch.location,
    })
  }

  function toggleFeature(feature: string) {
    setDraft((current) => {
      if (!current) return current

      const features = current.features.includes(feature)
        ? current.features.filter((item) => item !== feature)
        : [...current.features, feature]

      return { ...current, features }
    })
    setFormError('')
  }

  function updateClearPhotos(checked: boolean) {
    setClearPhotos(checked)
  }

  function saveDraft() {
    if (!draft || (dialog?.type !== 'create' && dialog?.type !== 'edit')) return
    if (!draft.name.trim()) {
      setFormError('Listing name is required.')
      return
    }
    if (!Number.isFinite(draft.quantity) || draft.quantity < 1) {
      setFormError('Quantity must be at least 1.')
      return
    }
    if (!Number.isFinite(draft.price) || draft.price < 1) {
      setFormError('Nightly rate must be at least $1.')
      return
    }

    if (dialog.type === 'create') {
      const id = Math.max(0, ...rooms.map((room) => room.id)) + 1
      setRooms((current) => [
        ...current,
        {
          ...draft,
          id,
          available: draft.quantity,
          relatedBookings: [],
        },
      ])
    } else {
      const room = rooms.find((item) => item.id === dialog.roomId)
      if (!room) throw new Error(`Room ${dialog.roomId} was not found.`)

      const reservedQuantity = Math.max(0, room.quantity - room.available)
      if (draft.quantity < reservedQuantity) {
        setFormError('Quantity cannot be lower than reserved inventory.')
        return
      }

      setRooms((current) =>
        current.map((item) =>
          item.id === room.id
            ? {
                ...item,
                ...draft,
                images: clearPhotos ? [] : draft.images,
                available: draft.quantity - reservedQuantity,
              }
            : item,
        ),
      )
    }

    closeModal()
  }

  function confirmDelete() {
    if (dialog?.type !== 'delete') return

    setRooms((current) => current.filter((room) => room.id !== dialog.roomId))
    closeModal()
  }

  function viewBooking(bookingId: number) {
    console.log('View booking:', bookingId)
  }

  return {
    rooms,
    dialog,
    activeRoom,
    draft,
    formError,
    clearPhotos,
    roomBranches,
    openAddRoom,
    openDetails,
    openEdit,
    requestDelete,
    cancelDelete,
    closeModal,
    updateDraft,
    selectBranch,
    toggleFeature,
    updateClearPhotos,
    saveDraft,
    confirmDelete,
    viewBooking,
  }
}

export default useRooms
