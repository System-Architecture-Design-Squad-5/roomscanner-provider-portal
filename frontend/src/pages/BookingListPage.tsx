import { PagePlaceholder } from './PagePlaceholder'

export function BookingListPage() {
  return (
    <PagePlaceholder
      title="Bookings"
      requirements={['PP-ROOM-M02', 'PP-BOOK', 'PP-MONEY-U01']}
      module="booking"
    />
  )
}
