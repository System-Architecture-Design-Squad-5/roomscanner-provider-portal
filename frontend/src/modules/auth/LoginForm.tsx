import { useEffect, useRef } from 'react'
import { Link, Navigate, useLocation } from 'react-router-dom'
import { Button } from '@/headless/button'
import { TextField } from '@/shared/form/FormField'
import './auth.css'
import { GoogleButton } from './GoogleButton'
import { useAuth } from './useAuth'
import { useLogin } from './useLogin'

export function LoginForm() {
  const { isAuthenticated, sessionExpired, signInStub } = useAuth()
  const { values, errors, failure, rejections, setValue, submit } = useLogin()
  const from = (useLocation().state as { from?: string } | null)?.from
  const form = useRef<HTMLFormElement>(null)

  useEffect(() => {
    if (rejections > 0) {
      form.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
    }
  }, [rejections])

  if (isAuthenticated) return <Navigate to={from ?? '/bookings'} replace />

  return (
    <section className="auth-card" aria-labelledby="login-title">
      <h1 id="login-title">{sessionExpired ? 'Sign in again' : 'Sign in'}</h1>
      {sessionExpired && !failure && (
        <p className="auth-alert" role="status">
          Your session expired. Please sign in again.
        </p>
      )}
      {failure && (
        <p className="auth-alert auth-alert--error" role="alert">
          {failure.message}
        </p>
      )}
      <form ref={form} noValidate onSubmit={(event) => event.preventDefault()}>
        <TextField
          label="Email or international phone"
          autoComplete="username"
          required
          value={values.identifier}
          error={errors.identifier}
          onChange={(event) => setValue('identifier', event.target.value)}
        />
        <TextField
          label="Password"
          type="password"
          autoComplete="current-password"
          required
          value={values.password}
          error={errors.password}
          onChange={(event) => setValue('password', event.target.value)}
        />
        <Button
          type="submit"
          onPress={submit}
          loadingText="Signing in…"
          disabled={failure?.kind === 'locked'}
        >
          {failure?.kind === 'unavailable' ? 'Try again' : 'Sign in'}
        </Button>
      </form>
      <GoogleButton from={from} />
      <p>
        New provider? <Link to="/register">Create account</Link>
      </p>
      {/* TODO(PP-LOGIN): remove once account-service can sign in (#189). */}
      <Button variant="secondary" onPress={signInStub}>
        Continue as demo provider
      </Button>
    </section>
  )
}
