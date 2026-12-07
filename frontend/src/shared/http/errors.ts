/** One entry of `error.details` in the standard error body. */
export interface ErrorDetail {
  field: string
  issue: string
}

/** The `error` object of the standard error body: `{ "error": { code, httpStatus, message, ... } }`. */
export interface ApiErrorBody {
  code: string
  httpStatus: number
  message?: string
  details?: ErrorDetail[]
  requestId?: string
  timestamp?: string
  /** Operation-specific fields, e.g. availableQuantity. */
  [extra: string]: unknown
}

/** Any non-2xx answer. `code` is the backend error code, e.g. VALIDATION_ERROR. */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly body: ApiErrorBody | null
  readonly traceId: string | null

  constructor(status: number, body: ApiErrorBody | null, traceId: string | null) {
    super(body?.message ?? `Request failed with status ${status}`)
    this.name = 'ApiError'
    this.status = status
    this.code = body?.code ?? 'UNKNOWN_ERROR'
    this.body = body
    this.traceId = traceId
  }

  get details(): ErrorDetail[] {
    return this.body?.details ?? []
  }
}

/**
 * 429 (rate limit) or 503 (service or partner unavailable): safe to try again later.
 * `retryAfterSeconds` comes from the Retry-After header when the gateway sends one.
 */
export class RetryableError extends ApiError {
  readonly retryAfterSeconds: number | null

  constructor(
    status: number,
    body: ApiErrorBody | null,
    traceId: string | null,
    retryAfterSeconds: number | null,
  ) {
    super(status, body, traceId)
    this.name = 'RetryableError'
    this.retryAfterSeconds = retryAfterSeconds
  }
}

/** The request never got an HTTP answer (offline, DNS, CORS, gateway down). */
export class NetworkError extends Error {
  constructor(cause: unknown) {
    super('Cannot reach the server. Check your connection and try again.', { cause })
    this.name = 'NetworkError'
  }
}
