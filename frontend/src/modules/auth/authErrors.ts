import { ApiError, NetworkError, RetryableError } from '@/shared/http/errors'

/** Every account-service error code the auth screens react to, and the copy they show. */
export const AUTH_ERROR_CODES = {
  validation: 'VALIDATION_ERROR',
  duplicate: 'STATE_CONFLICT',
} as const

const DUPLICATE_MESSAGES: Record<string, string> = {
  email: 'This email is already registered',
  phone: 'This phone number is already registered',
}

export interface FormErrors {
  fields: Record<string, string>
  message?: string
}

/** For a failure that is not about one field. */
export function toMessage(error: unknown): string {
  if (error instanceof RetryableError) {
    const wait = error.retryAfterSeconds
    return `The service is busy or unavailable. Please try again ${
      wait ? `in ${wait} seconds` : 'in a moment'
    }.`
  }
  if (error instanceof NetworkError) return error.message
  if (error instanceof ApiError && error.body?.message) return error.body.message
  return 'Something went wrong. Please try again.'
}

/** Puts server errors next to the fields in `fields`; anything else becomes a form message. */
export function toFormErrors(error: unknown, fields: readonly string[]): FormErrors {
  const result: FormErrors = { fields: {} }
  if (error instanceof ApiError) {
    for (const { field, issue } of error.details) {
      if (!fields.includes(field)) continue
      result.fields[field] =
        (error.code === AUTH_ERROR_CODES.duplicate && DUPLICATE_MESSAGES[field]) || issue
    }
  }
  if (Object.keys(result.fields).length === 0) result.message = toMessage(error)
  return result
}

export interface LoginError {
  kind: 'credentials' | 'unavailable' | 'other'
  message: string
}

export function toLoginError(error: unknown): LoginError {
  if (!(error instanceof ApiError)) return { kind: 'other', message: toMessage(error) }
  const retryAfter = error instanceof RetryableError ? error.retryAfterSeconds : null
  if (error.status === 401) {
    // Wrong password, not activated and locked look the same on purpose: the backend does not
    // reveal which accounts exist. So the message names every cause.
    return {
      kind: 'credentials',
      message:
        'Incorrect email, phone or password. A new account must be activated first, and 5 failed ' +
        'attempts within 60 seconds lock an account for 15 minutes.',
    }
  }
  if ([502, 503, 504].includes(error.status)) {
    const wait = retryAfter ? ` in ${retryAfter} seconds` : ' in a moment'
    return {
      kind: 'unavailable',
      message: `Sign-in is temporarily unavailable. Your details are fine, please try again${wait}.`,
    }
  }
  return { kind: 'other', message: toMessage(error) }
}
