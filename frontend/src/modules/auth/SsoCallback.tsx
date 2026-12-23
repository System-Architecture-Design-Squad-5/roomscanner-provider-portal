import { Link } from 'react-router-dom'
import './auth.css'
import { useSsoCallback } from './useSsoCallback'

export function SsoCallback() {
  const { error } = useSsoCallback()

  return (
    <section className="auth-card" aria-labelledby="sso-title">
      <h1 id="sso-title">{error ? 'Google sign-in failed' : 'Signing in with Google'}</h1>
      {error ? (
        <>
          <p className="auth-alert auth-alert--error" role="alert">
            {error}
          </p>
          <Link className="btn btn--secondary" to="/login">
            Back to sign in
          </Link>
        </>
      ) : (
        <p role="status">This can take a few seconds.</p>
      )}
    </section>
  )
}
