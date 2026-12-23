import { Link } from 'react-router-dom'
import { Button } from '@/headless/button'
import './auth.css'
import { useActivation } from './useActivation'

const TITLES = {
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
        {state.status === 'activating' && <p>This can take a few seconds.</p>}
        {state.status === 'success' && (
          <p className="auth-alert auth-alert--success">You can now sign in.</p>
        )}
        {state.status === 'invalid' && (
          <p className="auth-alert auth-alert--error">
            This link is invalid, has expired or was already used. If you have already activated
            your account, you can sign in.
          </p>
        )}
        {state.status === 'error' && (
          <p className="auth-alert auth-alert--error">{state.message}</p>
        )}
      </div>
      {state.status === 'error' && <Button onPress={retry}>Try again</Button>}
      {state.status !== 'activating' && (
        <Link className="btn btn--secondary" to="/login">
          Go to sign in
        </Link>
      )}
    </section>
  )
}
