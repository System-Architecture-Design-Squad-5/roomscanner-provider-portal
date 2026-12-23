import { useEffect, useState } from 'react'
import { useAppDispatch, useAppSelector } from '@/state/hooks'
import { activeBranchSelected } from '@/state/activeBranchSlice'
import { branchService } from '@/modules/branch/service/branchService'
import { mockRoomBranches, mockRooms } from '../mockData'
import { roomService } from '../service/roomService'
import type { Room, RoomBranchOption, RoomDialog, RoomFormValues } from '../model/room.types'

const USE_MOCK_DATA = true

const newRoomDraft: RoomFormValues = {
  branchId: '',
  name: '',
  providerName: '',
  location: '',
  type: 'Bunk Bed',
  maxOccupancy: 2,
  quantity: 1,
  price: 90,
  description: '',
  sizeSqm: 24.5,
  bedCount: 1,
  images: [],
  features: [],
  premiumDiscount: 0,
}

function getFormValues(room: Room): RoomFormValues {
  return {
    branchId: room.branchId,
    name: room.name,
    providerName: room.providerName,
    location: room.location,
    type: room.type,
    maxOccupancy: room.maxOccupancy,
    quantity: room.quantity,
    price: room.price,
    description: room.description,
    sizeSqm: room.sizeSqm,
    bedCount: room.bedCount,
    images: room.images,
    features: [...room.features],
    premiumDiscount: room.premiumDiscount,
  }
}

function useRooms() {
  const dispatch = useAppDispatch()
  const activeBranchSelection = useAppSelector((state) => state.activeBranch.selection)
  const [rooms, setRooms] = useState<Room[]>(USE_MOCK_DATA ? mockRooms : [])
  const [roomBranches, setRoomBranches] = useState<RoomBranchOption[]>(
    USE_MOCK_DATA ? mockRoomBranches : [],
  )
  const [dialog, setDialog] = useState<RoomDialog>(null)
  const [draft, setDraft] = useState<RoomFormValues | null>(null)
  const [formError, setFormError] = useState('')
  const [loadError, setLoadError] = useState('')
  const [clearPhotos, setClearPhotos] = useState(false)

  useEffect(() => {
    if (USE_MOCK_DATA) return

    let cancelled = false

    async function loadRooms() {
      try {
        const [vietnamBranches, singaporeBranches] = await Promise.all([
          branchService.list('VN'),
          branchService.list('SG'),
        ])
        const branches: RoomBranchOption[] = [...vietnamBranches, ...singaporeBranches].map(
          (branch) => ({
            branchId: branch.id,
            country: branch.country,
            name: branch.name,
            providerName: branch.name,
            location: branch.city,
          }),
        )
        const roomsByBranch = await Promise.all(branches.map((branch) => roomService.list(branch)))

        if (!cancelled) {
          setRoomBranches(branches)
          setRooms(roomsByBranch.flat())
          setLoadError('')
        }
      } catch (error) {
        if (!cancelled) {
          setLoadError(error instanceof Error ? error.message : 'Could not load rooms.')
        }
      }
    }

    void loadRooms()
    return () => {
      cancelled = true
    }
  }, [])

  useEffect(() => {
    if (activeBranchSelection || !roomBranches.length) return
    const firstBranch = roomBranches[0]
    dispatch(
      activeBranchSelected({
        id: firstBranch.branchId,
        country: firstBranch.country,
        name: firstBranch.name,
        city: firstBranch.location,
      }),
    )
  }, [activeBranchSelection, dispatch, roomBranches])

  const visibleRooms = activeBranchSelection
    ? rooms.filter(
        (room) =>
          room.branchId === activeBranchSelection.id &&
          room.country === activeBranchSelection.country,
      )
    : []
  const activeBranch =
    roomBranches.find(
      (branch) =>
        branch.branchId === activeBranchSelection?.id &&
        branch.country === activeBranchSelection.country,
    ) ??
    (activeBranchSelection
      ? {
          branchId: activeBranchSelection.id,
          country: activeBranchSelection.country,
          name: activeBranchSelection.name,
          providerName: activeBranchSelection.name,
          location: activeBranchSelection.city,
        }
      : undefined)
  const branchesForForm =
    activeBranch && !roomBranches.some((branch) => branch.branchId === activeBranch.branchId)
      ? [...roomBranches, activeBranch]
      : roomBranches
  const selectedRoom =
    dialog && 'roomId' in dialog
      ? (visibleRooms.find((room) => room.id === dialog.roomId) ?? null)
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
    const selectedBranch = activeBranch ?? roomBranches[0]
    if (!selectedBranch) {
      setLoadError('Create a branch before adding rooms.')
      return
    }
    setDraft({
      ...newRoomDraft,
      branchId: selectedBranch.branchId,
      providerName: selectedBranch.providerName,
      location: selectedBranch.location,
      features: [],
      images: [],
    })
    setFormError('')
    setClearPhotos(false)
    setDialog({ type: 'create' })
  }

  function openDetails(roomId: string) {
    setDraft(null)
    setDialog({ type: 'details', roomId })
  }

  function openEdit(roomId: string) {
    const room = rooms.find((item) => item.id === roomId)
    if (!room) throw new Error(`Room ${roomId} was not found.`)

    setDraft(getFormValues(room))
    setFormError('')
    setClearPhotos(false)
    setDialog({ type: 'edit', roomId })
  }

  function requestDelete(roomId: string) {
    setDialog({ type: 'delete', roomId })
  }

  function cancelDelete() {
    setDialog((current) =>
      current?.type === 'delete' ? { type: 'details', roomId: current.roomId } : current,
    )
  }

  function updateDraft(changes: Partial<RoomFormValues>) {
    setDraft((current) => (current ? { ...current, ...changes } : current))
    setFormError('')
  }

  function selectBranch(branchId: string) {
    const branch = branchesForForm.find((item) => item.branchId === branchId)
    if (!branch) throw new Error(`Branch ${branchId} was not found.`)

    updateDraft({
      branchId: branch.branchId,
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

  async function saveDraft() {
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
    if (!Number.isInteger(draft.maxOccupancy) || draft.maxOccupancy < 1) {
      setFormError('Maximum occupancy must be a whole number of at least 1.')
      return
    }
    if (!Number.isInteger(draft.bedCount) || draft.bedCount < 1) {
      setFormError('Bed count must be a whole number of at least 1.')
      return
    }
    if (!Number.isFinite(draft.sizeSqm) || draft.sizeSqm <= 0) {
      setFormError('Room size must be greater than 0.')
      return
    }

    if (dialog.type === 'create') {
      const branch = branchesForForm.find((item) => item.branchId === draft.branchId)
      if (!branch) {
        setFormError('Choose a valid branch.')
        return
      }

      if (USE_MOCK_DATA) {
        const room: Room = {
          ...draft,
          id: crypto.randomUUID(),
          branchId: branch.branchId,
          country: branch.country,
          providerName: branch.providerName,
          location: branch.location,
          available: draft.quantity,
          relatedBookings: [],
        }
        setRooms((current) => [...current, room])
        closeModal()
        return
      }

      try {
        const room = await roomService.create(branch, draft)
        setRooms((current) => [
          ...current,
          { ...room, images: draft.images, premiumDiscount: draft.premiumDiscount },
        ])
      } catch (error) {
        setFormError(error instanceof Error ? error.message : 'Could not save room.')
        return
      }
    } else {
      const room = rooms.find((item) => item.id === dialog.roomId)
      if (!room) throw new Error(`Room ${dialog.roomId} was not found.`)

      const reservedQuantity = Math.max(0, room.quantity - room.available)
      if (draft.quantity < reservedQuantity) {
        setFormError('Quantity cannot be lower than reserved inventory.')
        return
      }

      const branch = roomBranches.find((item) => item.branchId === room.branchId)
      if (!branch) {
        setFormError('Could not find the branch for this room.')
        return
      }

      if (USE_MOCK_DATA) {
        setRooms((current) =>
          current.map((item) =>
            item.id === room.id
              ? {
                  ...item,
                  ...draft,
                  branchId: branch.branchId,
                  country: branch.country,
                  images: clearPhotos ? [] : draft.images,
                  relatedBookings: room.relatedBookings,
                  available: draft.quantity - reservedQuantity,
                }
              : item,
          ),
        )
        closeModal()
        return
      }

      try {
        const updatedRoom = await roomService.update(room.id, branch, draft)
        setRooms((current) =>
          current.map((item) =>
            item.id === room.id
              ? {
                  ...updatedRoom,
                  images: clearPhotos ? [] : draft.images,
                  premiumDiscount: draft.premiumDiscount,
                  relatedBookings: room.relatedBookings,
                  available: updatedRoom.quantity - reservedQuantity,
                }
              : item,
          ),
        )
      } catch (error) {
        setFormError(error instanceof Error ? error.message : 'Could not update room.')
        return
      }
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
    rooms: visibleRooms,
    roomBranches: branchesForForm,
    activeBranch,
    loadError,
    dialog,
    activeRoom,
    draft,
    formError,
    clearPhotos,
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
