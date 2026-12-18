import type { Room } from '../model/room.types'

interface RoomDetailsProps {
  room: Room
  onClose: () => void
  onEdit: (roomId: number) => void
  onDelete: (roomId: number) => void
  onViewBooking: (bookingId: number) => void
}

function RoomDetails({ room, onClose, onEdit, onDelete, onViewBooking }: RoomDetailsProps) {
  const photoLabels = ['Bedroom', 'Bathroom', 'Balcony view', 'Lounge corner', 'Floor plan']

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
      {/* Background overlay */}
      <button
        type="button"
        aria-label="Close room details"
        onClick={onClose}
        className="absolute inset-0 bg-black/50 backdrop-blur-sm"
      />

      {/* Modal */}
      <section
        role="dialog"
        aria-modal="true"
        aria-labelledby="room-details-title"
        className="relative z-10 max-h-[90vh] w-full max-w-2xl overflow-y-auto rounded-2xl bg-[#f1f0eb] shadow-2xl"
      >
        {/* Header */}
        <div className="sticky top-0 z-10 flex items-center justify-between border-b border-[#deddd7] bg-[#f1f0eb] px-6 py-4">
          <h2 id="room-details-title" className="text-xl font-bold text-[#20262e]">
            {room.name}
          </h2>

          <button
            type="button"
            onClick={onClose}
            aria-label="Close"
            className="rounded-lg px-3 py-1 text-2xl text-[#737780] transition hover:bg-[#e5e3dc]"
          >
            ×
          </button>
        </div>

        <div className="space-y-6 p-6">
          {/* Room photo mosaic */}
          <div className="grid h-64 grid-cols-4 grid-rows-2 gap-2 overflow-hidden rounded-xl">
            {room.images.length > 0
              ? room.images.slice(0, 5).map(function (image, index) {
                  return (
                    <div key={index} className={index === 0 ? 'col-span-2 row-span-2' : ''}>
                      <img
                        src={image}
                        alt={`${room.name} photo ${index + 1}`}
                        className="h-full w-full rounded-lg object-cover"
                      />
                    </div>
                  )
                })
              : photoLabels.map(function (label, index) {
                  return (
                    <div
                      key={label}
                      className={`flex items-center justify-center rounded-lg bg-[#e3e1d9] text-sm text-[#77766f] ${
                        index === 0 ? 'col-span-2 row-span-2' : ''
                      }`}
                    >
                      {label}
                    </div>
                  )
                })}
          </div>

          {/* Provider and room information */}
          <div className="space-y-4">
            <div className="flex items-center justify-between border-b border-[#deddd7] pb-3">
              <span className="text-sm text-[#737780]">Provider</span>

              <span className="font-semibold text-[#20262e]">
                {room.providerName} · {room.location}
              </span>
            </div>

            <div className="flex items-center justify-between border-b border-[#deddd7] pb-3">
              <span className="text-sm text-[#737780]">Room type</span>

              <span className="font-semibold text-[#20262e]">{room.type}</span>
            </div>

            <div className="flex items-center justify-between border-b border-[#deddd7] pb-3">
              <span className="text-sm text-[#737780]">Nightly rate</span>

              <span className="font-bold text-[#20262e]">${room.price.toFixed(2)} / night</span>
            </div>

            <div className="flex items-center justify-between border-b border-[#deddd7] pb-3">
              <span className="text-sm text-[#737780]">Available tonight</span>

              <span className="font-semibold text-[#20262e]">
                {room.available} of {room.quantity}
              </span>
            </div>

            <div className="flex items-center justify-between border-b border-[#deddd7] pb-3">
              <span className="text-sm text-[#737780]">Premium discount</span>

              <span className="font-semibold text-[#77501e]">{room.premiumDiscount}%</span>
            </div>
          </div>

          {/* Room features */}
          <div>
            <h3 className="mb-3 font-semibold text-[#20262e]">Room features</h3>

            <div className="flex flex-wrap gap-2">
              {room.features.map(function (feature) {
                return (
                  <span
                    key={feature}
                    className="rounded-full bg-white px-3 py-2 text-sm text-[#555b64]"
                  >
                    {feature}
                  </span>
                )
              })}
            </div>
          </div>

          {/* Actions */}
          <div className="flex gap-3 border-b border-[#deddd7] pb-6">
            <button
              type="button"
              onClick={() => onEdit(room.id)}
              className="flex-1 rounded-lg bg-[#32558b] px-5 py-3 text-sm font-semibold text-white transition-all duration-200 ease-out hover:-translate-y-1 hover:bg-[#274570] hover:shadow-lg active:translate-y-0"
            >
              Edit room
            </button>

            <button
              type="button"
              onClick={() => onDelete(room.id)}
              className="flex-1 rounded-lg border border-[#b94a48] px-5 py-3 text-sm font-semibold text-[#b94a48] transition-all duration-200 ease-out hover:-translate-y-1 hover:bg-[#b94a48] hover:text-white hover:shadow-lg active:translate-y-0"
            >
              Delete listing
            </button>
          </div>

          {/* Related bookings */}
          <div>
            <h3 className="mb-3 font-semibold text-[#20262e]">Related bookings</h3>

            {room.relatedBookings.length > 0 ? (
              <div className="space-y-2">
                {room.relatedBookings.map(function (booking) {
                  return (
                    <button
                      key={booking.id}
                      type="button"
                      onClick={() => onViewBooking(booking.id)}
                      className="group flex w-full items-center justify-between rounded-lg border border-[#deddd7] bg-white px-4 py-3 text-left transition-all duration-200 ease-out hover:-translate-y-1 hover:border-[#d7c98f] hover:bg-[#eee5bd] hover:shadow-md active:translate-y-0"
                    >
                      <span className="font-medium text-[#32558b]">#{booking.id}</span>

                      <span
                        className={`rounded-full px-3 py-1 text-xs font-semibold transition-colors duration-200 group-hover:bg-transparent ${
                          booking.status === 'Pending'
                            ? 'bg-[#fff0d9] text-[#94621e]'
                            : booking.status === 'Confirmed'
                              ? 'bg-[#e4f1e8] text-[#34734a]'
                              : 'bg-[#ececef] text-[#666b73]'
                        }`}
                      >
                        {booking.status}
                      </span>
                    </button>
                  )
                })}
              </div>
            ) : (
              <p className="rounded-lg bg-white p-4 text-sm text-[#737780]">
                No related bookings found.
              </p>
            )}
          </div>
        </div>
      </section>

    </div>
  )
}

export default RoomDetails
