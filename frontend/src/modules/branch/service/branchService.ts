import { API_PATHS } from '@/shared/config/urls'
import { httpClient } from '@/shared/http/httpClient'
import type { Branch, BranchCountry, BranchFormValues } from '../model/branch.types'

interface BranchResponse {
  branchId: string
  branchName: string
  description: string | null
  location: {
    addressLine: string
    city: string
    country: BranchCountry
    timeZone: string
  }
  branchPhone: string | null
  checkInTime: string | null
  checkOutTime: string | null
}

export interface CreateBranchInput extends BranchFormValues {
  country: BranchCountry
  description?: string
  branchPhone?: string
  checkInTime?: string
  checkOutTime?: string
}

export type UpdateBranchInput = Partial<BranchFormValues> & {
  description?: string
  branchPhone?: string
  checkInTime?: string
  checkOutTime?: string
}

function toBranch(response: BranchResponse): Branch {
  return {
    id: response.branchId,
    name: response.branchName,
    address: response.location.addressLine,
    city: response.location.city,
    country: response.location.country,
  }
}

function toCreateRequest(input: CreateBranchInput) {
  return {
    branchName: input.name,
    addressLine: input.address,
    city: input.city,
    country: input.country,
    description: input.description,
    branchPhone: input.branchPhone,
    checkInTime: input.checkInTime,
    checkOutTime: input.checkOutTime,
  }
}

function toUpdateRequest(input: UpdateBranchInput) {
  return {
    branchName: input.name,
    addressLine: input.address,
    city: input.city,
    description: input.description,
    branchPhone: input.branchPhone,
    checkInTime: input.checkInTime,
    checkOutTime: input.checkOutTime,
  }
}

function branchUrl(branchId: string) {
  return `${API_PATHS.branch.branches}/${encodeURIComponent(branchId)}`
}

export const branchService = {
  list(country: BranchCountry): Promise<Branch[]> {
    return httpClient
      .get<BranchResponse[]>(API_PATHS.branch.branches, { query: { country } })
      .then((rows) => rows.map(toBranch))
  },

  get(branchId: string, country: BranchCountry): Promise<Branch> {
    return httpClient
      .get<BranchResponse>(branchUrl(branchId), { query: { country } })
      .then(toBranch)
  },

  create(input: CreateBranchInput): Promise<Branch> {
    return httpClient
      .post<BranchResponse>(API_PATHS.branch.branches, toCreateRequest(input))
      .then(toBranch)
  },

  update(branchId: string, country: BranchCountry, changes: UpdateBranchInput): Promise<Branch> {
    return httpClient
      .patch<BranchResponse>(branchUrl(branchId), toUpdateRequest(changes), { query: { country } })
      .then(toBranch)
  },
}
