import { useEffect, useRef } from 'react'
import { Link } from 'react-router-dom'
import { Button } from '@/headless/button'
import './auth.css'
import { ResendNotice } from './ResendNotice'
import { useResendActivation } from './useResendActivation'

/** Shown after a local registration: the account stays inactive until the link is opened. */
export function ActivationPending({ email }: { email: string }) {
  const { notice, resend } = useResendActivation(email)
  const heading = useRef<HTMLHeadingElement>(null)
  useEffect(() => heading.current?.focus(), [])

  return (
    <section className="auth-card" aria-labelledby="pending-title">
      <h1 id="pending-title" ref={heading} tabIndex={-1}>
        Check your email
      </h1>
      <p>
        We sent an activation link to <strong>{email}</strong>. Open it to activate your account
        before signing in.
      </p>
      <p className="auth-alert">Activation pending</p>
      <ResendNotice notice={notice} />
      <Button onPress={resend} loadingText="Sending…">
        Resend email
      </Button>
      <Link className="btn btn--secondary" to="/login">
        Back to sign in
      </Link>
    </section>
  )
}
