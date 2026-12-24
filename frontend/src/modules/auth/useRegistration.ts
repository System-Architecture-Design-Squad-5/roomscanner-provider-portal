import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { tokenStore } from '@/shared/http/tokenStore'
import {
  MAX_ADDRESS,
  MAX_COMPANY_NAME,
  normalizeEmail,
  normalizePhone,
  validateCountry,
  validateEmail,
  validatePassword,
  validatePhone,
  validateRepeatPassword,
  validateText,
} from '@/shared/validation/validators'
import { useAppDispatch } from '@/state/hooks'
import { profileLoaded } from '@/state/profileSlice'
import { toFormErrors } from './authErrors'
import { authService, type RegistrationRequest } from './authService'

export type RegistrationField = keyof RegistrationRequest

const LOCAL_FIELDS: RegistrationField[] = [
  'email',
  'phone',
  'countryOfResidence',
  'companyName',
  'address',
  'password',
  'repeatPassword',
]

/** A Google account never gets an email, password or repeat-password field (PP-REG-U02). */
const SSO_FIELDS: RegistrationField[] = ['phone', 'countryOfResidence', 'companyName', 'address']

/** What the Google callback hands over when the account is not complete yet. */
export interface SsoSignUp {
  signUpToken: string
  email: string
  /** Fields Google did not supply. All of SSO_FIELDS when absent. */
  missingFields?: string[]
}

const EMPTY: RegistrationRequest = {
  email: '',
  phone: '',
  countryOfResidence: '',
  companyName: '',
  address: '',
  password: '',
  repeatPassword: '',
}

function validate(values: RegistrationRequest, field: RegistrationField): string | undefined {
  switch (field) {
    case 'email':
      return validateEmail(values.email)
    case 'phone':
      return validatePhone(values.phone)
    case 'countryOfResidence':
      return validateCountry(values.countryOfResidence)
    case 'companyName':
      return validateText(values.companyName, 'Company name', MAX_COMPANY_NAME)
    case 'address':
      return validateText(values.address, 'Address', MAX_ADDRESS)
    case 'password':
      return validatePassword(values.password)
    case 'repeatPassword':
      return validateRepeatPassword(values.repeatPassword, values.password)
  }
}

export function useRegistration(sso?: SsoSignUp) {
  const fields = sso
    ? SSO_FIELDS.filter((field) => sso.missingFields?.includes(field) ?? true)
    : LOCAL_FIELDS
  const dispatch = useAppDispatch()
  const navigate = useNavigate()
  const [values, setValues] = useState(EMPTY)
  const [errors, setErrors] = useState<Partial<Record<RegistrationField, string>>>({})
  const [formError, setFormError] = useState<string>()
  /** Counts rejected submits, so the form can move focus to the first error each time. */
  const [rejections, setRejections] = useState(0)
  const [submitted, setSubmitted] = useState<{ email: string }>()

  const setValue = (field: RegistrationField, value: string) => {
    setValues((current) => ({ ...current, [field]: value }))
    setErrors((current) => ({ ...current, [field]: undefined }))
  }

  const reject = (next: typeof errors, message?: string) => {
    setErrors(next)
    setFormError(message)
    setRejections((count) => count + 1)
  }

  const submit = async () => {
    const invalid: typeof errors = {}
    for (const field of fields) {
      const error = validate(values, field)
      if (error) invalid[field] = error
    }
    if (Object.keys(invalid).length > 0) return reject(invalid)

    setErrors({})
    setFormError(undefined)
    const body: RegistrationRequest = {
      ...values,
      email: normalizeEmail(values.email),
      phone: normalizePhone(values.phone),
      companyName: values.companyName.trim(),
      address: values.address.trim(),
    }
    try {
      if (sso) {
        await authService.completeSsoRegistration({
          signUpToken: sso.signUpToken,
          ...Object.fromEntries(fields.map((field) => [field, body[field]])),
        })
        try {
          dispatch(profileLoaded(await authService.currentProfile()))
          return navigate('/bookings', { replace: true })
        } catch {
          // The account exists, so do not offer the form again; the user can sign in with Google.
          tokenStore.clear()
        }
      } else {
        await authService.register(body)
      }
      setValues(EMPTY) // do not keep the password around
      setSubmitted({ email: sso?.email ?? body.email })
    } catch (error) {
      const failure = toFormErrors(error, fields)
      reject(failure.fields, failure.message)
    }
  }

  return {
    fields,
    values,
    errors,
    formError,
    rejections,
    submitted,
    setValue,
    submit,
  }
}
