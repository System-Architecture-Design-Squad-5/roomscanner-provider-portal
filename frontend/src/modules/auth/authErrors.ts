import { ApiError, NetworkError, RetryableError } from '@/shared/http/errors'

/**
 * Every account-service error code the auth screens react to, and the copy they show. Codes and
 * field names follow backend #186 (branch feat/186-provider-registration).
 */
export const AUTH_ERROR_CODES = {
  validation: 'VALIDATION_ERROR',
  duplicate: 'STATE_CONFLICT',
  // TODO(contract): confirm against API contract (#189, #257). No backend sends these yet.
  locked: 'ACCOUNT_LOCKED',
  activationRequired: 'ACTIVATION_REQUIRED',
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
  kind: 'credentials' | 'locked' | 'activation' | 'unavailable' | 'other'
  message: string
}

function lockedMessage(seconds: number | null) {
  const minutes = seconds ? Math.ceil(seconds / 60) : 0
  const wait = minutes ? `in ${minutes} minute${minutes === 1 ? '' : 's'}` : 'later'
  return `Account locked after 5 failed attempts in 60 seconds. Try again ${wait}.`
}

export function toLoginError(error: unknown): LoginError {
  if (!(error instanceof ApiError)) return { kind: 'other', message: toMessage(error) }
  const retryAfter = error instanceof RetryableError ? error.retryAfterSeconds : null
  if (error.code === AUTH_ERROR_CODES.locked) {
    return { kind: 'locked', message: lockedMessage(retryAfter) }
  }
  if (error.code === AUTH_ERROR_CODES.activationRequired) {
    return {
      kind: 'activation',
      message: 'Activation required. Open the link in your activation email, then sign in.',
    }
  }
  if (error.status === 401) {
    return {
      kind: 'credentials',
      message: 'Incorrect email, phone or password. Check your details and try again.',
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
