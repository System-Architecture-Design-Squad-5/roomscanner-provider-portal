import { Link } from 'react-router-dom'
import { Button } from '@/headless/button'
import './auth.css'
import { ResendActivationForm } from './ResendActivationForm'
import { useActivation } from './useActivation'

const TITLES = {
  missing: 'Activate your account',
  activating: 'Activating your account…',
  success: 'Account activated',
  invalid: 'Activation link not valid',
  error: 'Activation not completed',
}

export function ActivationResult() {
  const { state, retry } = useActivation()

  return (
    <section className="auth-card" aria-labelledby="activation-title">
      <h1 id="activation-title">{TITLES[state.status]}</h1>
      <div role="status">
        {state.status === 'missing' && (
          <p>
            Open the link we emailed you. If it is lost or expired, enter your email to get a new
            one.
          </p>
        )}
        {state.status === 'activating' && <p>This can take a few seconds.</p>}
        {state.status === 'success' && (
          <p className="auth-alert auth-alert--success">You can now sign in.</p>
        )}
        {state.status === 'invalid' && (
          <p className="auth-alert auth-alert--error">
            This link is invalid, has expired or was already used. If you have already activated
            your account, you can sign in. Otherwise, get a new link below.
          </p>
        )}
        {state.status === 'error' && (
          <p className="auth-alert auth-alert--error">{state.message}</p>
        )}
      </div>
      {(state.status === 'missing' || state.status === 'invalid') && <ResendActivationForm />}
      {state.status === 'error' && <Button onPress={retry}>Try again</Button>}
      {state.status !== 'activating' && (
        <Link className="btn btn--secondary" to="/login">
          Go to sign in
        </Link>
      )}
    </section>
  )
}
