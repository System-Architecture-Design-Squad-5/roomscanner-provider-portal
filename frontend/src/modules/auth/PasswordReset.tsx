import { useLayoutEffect, useState, type FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { TextField } from '@/shared/form/FormField'
import { ApiError, NetworkError } from '@/shared/http/errors'
import { AUTH_ERROR_CODES, toFormErrors, toMessage, type FormErrors } from './authErrors'
import { passwordResetService, resetRequestPage, type ResetLink } from './passwordResetService'
import './auth.css'

export function PasswordResetRequest() {
  const [email, setEmail] = useState('')
  const [pending, setPending] = useState(false)
  const [accepted, setAccepted] = useState(false)
  const [error, setError] = useState<string>()

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return
    setPending(true)
    setError(undefined)
    try {
      await passwordResetService.request(email.trim())
      setAccepted(true)
    } catch (failure) {
      setError(toMessage(failure))
    } finally {
      setPending(false)
    }
  }

  return (
    <section className="auth-card" aria-labelledby="reset-request-title">
      <h1 id="reset-request-title">Reset your password</h1>
      {accepted ? (
        <p role="status" className="auth-alert auth-alert--success">
          If that email belongs to an activated local account, check its inbox for a reset link.
        </p>
      ) : (
        <form onSubmit={(event) => void submit(event)}>
          {error && (
            <p role="alert" className="auth-alert auth-alert--error">
              {error}
            </p>
          )}
          <TextField
            label="Registered email"
            type="email"
            autoComplete="email"
            required
            maxLength={254}
            value={email}
            onChange={(event) => setEmail(event.target.value)}
          />
          <button type="submit" className="btn btn--primary" disabled={pending}>
            {pending ? 'Sending…' : 'Send reset link'}
          </button>
        </form>
      )}
      <Link to="/login">Back to sign in</Link>
    </section>
  )
}

function parseLink(hash: string): ResetLink | null {
  const params = new URLSearchParams(hash.slice(1))
  const [shard, extraShard] = params.getAll('shard')
  const [token, extraToken] = params.getAll('token')
  if (extraShard !== undefined || extraToken !== undefined) return null
  if ((shard !== '0' && shard !== '1') || !token || !/^pr1_[A-Za-z0-9_-]{43}$/.test(token))
    return null
  return { shardNo: Number(shard), token }
}

export function PasswordResetConfirm() {
  const { hash, pathname } = useLocation()
  const navigate = useNavigate()
  const [link, setLink] = useState(() => parseLink(hash))
  const [password, setPassword] = useState('')
  const [repeatPassword, setRepeatPassword] = useState('')
  const [pending, setPending] = useState(false)
  const [errors, setErrors] = useState<FormErrors>({ fields: {} })
  const [outcome, setOutcome] = useState<'changed' | 'unlock-unconfirmed'>()

  useLayoutEffect(() => {
    if (!hash) return
    // A new URL replaces the previous link before we strip the fragment.
    // oxlint-disable-next-line react/set-state-in-effect
    setLink(parseLink(hash))
    setOutcome(undefined)
    setErrors({ fields: {} })
    setPassword('')
    setRepeatPassword('')
    // Keep the credential in memory, not in the address bar or browser history.
    void navigate({ pathname }, { replace: true })
  }, [hash, navigate, pathname])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!link || pending) return
    setPending(true)
    setErrors({ fields: {} })
    try {
      const result = await passwordResetService.confirm(link, password, repeatPassword)
      setOutcome(
        result.status === 'PASSWORD_CHANGED_UNLOCK_UNCONFIRMED' ? 'unlock-unconfirmed' : 'changed',
      )
      setLink(null)
      setPassword('')
      setRepeatPassword('')
    } catch (error) {
      if (
        error instanceof ApiError &&
        error.code === AUTH_ERROR_CODES.validation &&
        !error.details.length
      ) {
        setLink(null)
        setPassword('')
        setRepeatPassword('')
      } else if (error instanceof NetworkError) {
        setErrors({
          fields: {},
          message:
            'Could not confirm whether your password changed. Try signing in with the new password before requesting another link.',
        })
      } else {
        setErrors(toFormErrors(error, ['password', 'repeatPassword']))
      }
    } finally {
      setPending(false)
    }
  }

  return (
    <section className="auth-card" aria-labelledby="reset-confirm-title">
      <h1 id="reset-confirm-title">Choose a new password</h1>
      {outcome ? (
        <p
          role="status"
          className={`auth-alert ${outcome === 'changed' ? 'auth-alert--success' : 'auth-alert--warning'}`}
        >
          {outcome === 'changed'
            ? 'Your password changed. Sign in with your new password.'
            : 'Your password changed, but sign-in may stay locked until the lock expires. Do not reuse this link.'}
        </p>
      ) : !link ? (
        <>
          <p role="alert" className="auth-alert auth-alert--error">
            This reset link is invalid or no longer usable.
          </p>
          <Link to={resetRequestPage}>Request a new reset link</Link>
        </>
      ) : (
        <form onSubmit={(event) => void submit(event)}>
          {errors.message && (
            <p role="alert" className="auth-alert auth-alert--error">
              {errors.message}
            </p>
          )}
          <p>Use at least 8 characters with a digit, uppercase letter and special character.</p>
          <TextField
            label="New password"
            type="password"
            autoComplete="new-password"
            required
            maxLength={256}
            value={password}
            error={errors.fields.password}
            onChange={(event) => setPassword(event.target.value)}
          />
          <TextField
            label="Repeat new password"
            type="password"
            autoComplete="new-password"
            required
            maxLength={256}
            value={repeatPassword}
            error={errors.fields.repeatPassword}
            onChange={(event) => setRepeatPassword(event.target.value)}
          />
          <button type="submit" className="btn btn--primary" disabled={pending}>
            {pending ? 'Saving…' : 'Set new password'}
          </button>
        </form>
      )}
      <Link to="/login">Back to sign in</Link>
    </section>
  )
}
