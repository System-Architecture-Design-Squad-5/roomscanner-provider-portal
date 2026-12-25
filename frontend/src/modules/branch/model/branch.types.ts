export type BranchCountry = 'VN' | 'SG'

export interface Branch {
  id: string
  name: string
  address: string
  city: string
  country: BranchCountry
}

export interface BranchFormValues {
  name: string
  address: string
  city: string
}
