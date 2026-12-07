import { PagePlaceholder } from './PagePlaceholder'

export function DiscountsPage() {
  return (
    <PagePlaceholder
      title="Discounts"
      requirements={['PP-DISCOUNT-S01', 'PP-DISCOUNT-S02']}
      module="discount"
    />
  )
}
