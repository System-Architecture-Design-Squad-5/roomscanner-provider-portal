import DataTable from '@/headless/data-table/DataTable'
import Dialog from '@/headless/dialog/Dialog'
import useRooms from '../hooks/useRooms'
import RoomCard from './RoomCard'
import RoomDetails from './RoomDetails'
import EditRoom from './EditRoom'

function Room() {
  const {
    rooms,
    loadError,
    activeBranch,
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
  } = useRooms()

  return (
    <section className="min-h-full bg-[#f1f0eb] py-6 md:py-8">
      <div className="mx-auto w-[92%] max-w-[1250px]">
        {/* Page heading */}
        <div className="mb-8 flex flex-wrap items-center justify-between gap-4">
          <div>
            <h1 className="text-3xl font-bold tracking-tight text-[#20262e]">Room listings</h1>

            <p className="mt-2 text-sm text-[#737780]">
              {activeBranch
                ? `Showing rooms for ${activeBranch.name} · ${activeBranch.location}.`
                : 'Select an active branch from the Branches page to view its rooms.'}
            </p>
          </div>

          <button
            type="button"
            onClick={openAddRoom}
            className="rounded-lg bg-[#32558b] px-5 py-3 text-sm font-semibold text-white shadow-sm transition hover:bg-[#274570]"
          >
            + Add room
          </button>
        </div>

        {loadError && (
          <p className="mb-4 text-sm text-[#a62031]" role="alert">
            {loadError}
          </p>
        )}

        {/* Room cards */}
        <DataTable
          rows={rooms}
          columns={[
            {
              key: 'name',
              header: 'Room name',
              sortable: false,
            },
          ]}
          gridColumns={3}
          rowTemplate={(room) => <RoomCard room={room} onView={openDetails} />}
          emptyTemplate={
            <div className="rounded-xl border border-dashed border-[#c9c7bd] bg-white p-12 text-center">
              <h3 className="text-lg font-semibold text-[#20262e]">No rooms found</h3>

              <p className="mt-2 text-sm text-[#737780]">
                Add your first room listing to get started.
              </p>
            </div>
          }
        />
      </div>

      {/* Room Details Modal */}
      {dialog?.type === 'details' && activeRoom && (
        <RoomDetails
          room={activeRoom}
          onClose={closeModal}
          onEdit={openEdit}
          onDelete={requestDelete}
          onViewBooking={viewBooking}
        />
      )}
      {(dialog?.type === 'create' || dialog?.type === 'edit') && draft && (
        <EditRoom
          values={draft}
          mode={dialog.type}
          branches={roomBranches}
          formError={formError}
          clearPhotos={clearPhotos}
          onClose={closeModal}
          onChange={updateDraft}
          onBranchChange={selectBranch}
          onFeatureToggle={toggleFeature}
          onClearPhotosChange={updateClearPhotos}
          onSave={saveDraft}
        />
      )}
      {dialog?.type === 'delete' && activeRoom && (
        <Dialog
          isOpen
          title="Delete listing?"
          message="The room will move to the archive. Existing references are preserved."
          confirmLabel="Delete listing"
          onConfirm={confirmDelete}
          onClose={cancelDelete}
        />
      )}
    </section>
  )
}

export default Room
