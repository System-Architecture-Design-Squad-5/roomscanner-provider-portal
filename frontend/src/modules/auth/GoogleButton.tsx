import { useState } from 'react'
import { Button } from '@/headless/button'
import { startGoogleSignIn } from './googleSso'

export function GoogleButton({ from }: { from?: string }) {
  const [unavailable, setUnavailable] = useState(false)

  return (
    <>
      <Button variant="secondary" onPress={() => setUnavailable(!startGoogleSignIn(from))}>
        Continue with Google
      </Button>
      {unavailable && (
        <p className="auth-alert auth-alert--error" role="alert">
          Google sign-in is not set up in this environment.
        </p>
      )}
    </>
  )
}
