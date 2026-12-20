import { ApiError, NetworkError, RetryableError } from '@/shared/http/errors'

/**
 * Every account-service error code the auth screens react to, and the copy they show. Codes and
 * field names follow backend #186 (branch feat/186-provider-registration).
 */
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
