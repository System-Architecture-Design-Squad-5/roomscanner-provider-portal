import { useCallback, useEffect, useRef, useState } from 'react'
import { toFormErrors, toMessage } from '@/modules/auth/authErrors'
import {
  MAX_ADDRESS,
  MAX_COMPANY_NAME,
  normalizeEmail,
  normalizePhone,
  validateCountry,
  validateEmail,
  validatePhone,
  validateText,
} from '@/shared/validation/validators'
import { useAppDispatch, useAppSelector } from '@/state/hooks'
import { logoChanged, profileLoaded } from '@/state/profileSlice'
import { accountProfileService, type ProfileUpdate } from './accountProfileService'

export type ProfileField = keyof ProfileUpdate

const FIELDS: ProfileField[] = ['email', 'companyName', 'phone', 'countryOfResidence', 'address']

const VALIDATORS: Record<ProfileField, (value: string) => string | undefined> = {
  email: validateEmail,
  companyName: (value) => validateText(value, 'Company name', MAX_COMPANY_NAME),
  phone: validatePhone,
  countryOfResidence: validateCountry,
  address: (value) => validateText(value, 'Address', MAX_ADDRESS),
}

const NORMALIZERS: Record<ProfileField, (value: string) => string> = {
  email: normalizeEmail,
  companyName: (value) => value.trim(),
  phone: normalizePhone,
  countryOfResidence: (value) => value,
  address: (value) => value.trim(),
}

export function useAccountProfile() {
  const dispatch = useAppDispatch()
  const profile = useAppSelector((state) => state.profile.profile)
  const [loading, setLoading] = useState(true)
  const [loadError, setLoadError] = useState<string>()
  /** Null while viewing. Typed values live here until they are saved or discarded. */
  const [draft, setDraft] = useState<Record<ProfileField, string> | null>(null)
  const [errors, setErrors] = useState<Partial<Record<ProfileField, string>>>({})
  const [saveError, setSaveError] = useState<string>()
  const [saved, setSaved] = useState(false)
  const [rejections, setRejections] = useState(0)
  // A late answer must not sign a user back in after they left the page or signed out.
  const mounted = useRef(true)

  const load = useCallback(async () => {
    try {
      const fresh = await accountProfileService.getProfile()
      if (mounted.current) {
        dispatch(profileLoaded(fresh))
        setLoadError(undefined)
      }
    } catch (error) {
      if (mounted.current) setLoadError(toMessage(error))
    }
    if (mounted.current) setLoading(false)
  }, [dispatch])

  useEffect(() => {
    mounted.current = true
    void (async () => {
      await load()
    })()
    return () => {
      mounted.current = false
    }
  }, [load])

  const fields = FIELDS.filter((field) => field !== 'email' || profile?.authProvider !== 'GOOGLE')
  const savedValue = (field: ProfileField) => profile?.[field] ?? ''

  const edit = () => {
    setDraft(
      Object.fromEntries(FIELDS.map((f) => [f, savedValue(f)])) as Record<ProfileField, string>,
    )
    setSaved(false)
  }

  const discard = () => {
    setDraft(null)
    setErrors({})
    setSaveError(undefined)
  }

  const setValue = (field: ProfileField, value: string) => {
    setDraft((current) => current && { ...current, [field]: value })
    setErrors((current) => ({ ...current, [field]: undefined }))
  }

  const isChanged = (field: ProfileField) => draft !== null && draft[field] !== savedValue(field)

  const reject = (next: typeof errors, message?: string) => {
    setErrors(next)
    setSaveError(message)
    setRejections((count) => count + 1)
  }

  const save = async () => {
    if (!draft) return
    // Only changed fields: an untouched value from the server is not ours to reject.
    const changed = fields.filter(isChanged)
    const invalid: typeof errors = {}
    for (const field of changed) {
      const error = VALIDATORS[field](draft[field])
      if (error) invalid[field] = error
    }
    if (Object.keys(invalid).length > 0) return reject(invalid)
    if (changed.length === 0) return discard()

    setErrors({})
    setSaveError(undefined)
    try {
      const updated = await accountProfileService.updateProfile(
        Object.fromEntries(changed.map((field) => [field, NORMALIZERS[field](draft[field])])),
      )
      if (!mounted.current) return
      dispatch(profileLoaded(updated))
      setDraft(null)
      setSaved(true)
    } catch (error) {
      const failure = toFormErrors(error, changed)
      reject(
        failure.fields,
        failure.message && "Couldn't save your profile. Your edits are still here.",
      )
    }
  }

  const uploadLogo = async (file: File) => {
    const { logoUrl } = await accountProfileService.uploadLogo(file)
    // Changes the logo only, so a save that finished during the upload is not undone.
    dispatch(logoChanged(logoUrl))
  }

  return {
    profile,
    loading,
    loadError,
    reload: load,
    fields,
    draft,
    errors,
    saveError,
    saved,
    rejections,
    hasChanges: fields.some(isChanged),
    isChanged,
    savedValue,
    edit,
    discard,
    setValue,
    save,
    uploadLogo,
  }
}
