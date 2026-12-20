import { CDN_BASE_URL, API_PATHS } from '@/shared/config/urls'
import { httpClient } from '@/shared/http/httpClient'
import type { ProviderProfile } from '@/state/profileSlice'

// TODO(contract): confirm against API contract (#192, #193): paths, field names and methods.
const PROFILE_PATH = `${API_PATHS.accountProfile.accounts}/me`
const LOGO_PATH = `${PROFILE_PATH}/logo`

export type ProfileUpdate = Partial<
  Pick<ProviderProfile, 'email' | 'phone' | 'countryOfResidence' | 'companyName' | 'address'>
>

export const accountProfileService = {
  getProfile: () => httpClient.get<ProviderProfile>(PROFILE_PATH),

  /** Sends only the changed fields; answers with the saved profile. */
  updateProfile: (changes: ProfileUpdate) =>
    httpClient.patch<ProviderProfile>(PROFILE_PATH, changes),

  /** The backend resizes and compresses the image (PP-PROFILE-M01). */
  uploadLogo(file: File) {
    const form = new FormData()
    form.append('file', file)
    return httpClient.put<{ logoUrl: string }>(LOGO_PATH, form)
  },
}

/** The backend may answer with a full address or with a path on the CDN. */
export const logoSrc = (logoUrl?: string | null) =>
  !logoUrl || /^(https?:|blob:|data:)/.test(logoUrl)
    ? logoUrl
    : `${CDN_BASE_URL}/${logoUrl.replace(/^\/+/, '')}`
