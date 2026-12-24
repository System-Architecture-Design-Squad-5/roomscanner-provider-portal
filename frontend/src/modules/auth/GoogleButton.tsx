import { useState } from 'react'
import { Button } from '@/headless/button'
import { toMessage } from './authErrors'
import { startGoogleSignIn } from './googleSso'

export function GoogleButton({ from }: { from?: string }) {
  const [error, setError] = useState<string>()

  const start = async () => {
    setError(undefined)
    try {
      await startGoogleSignIn(from)
    } catch (failure) {
      setError(toMessage(failure))
    }
  }

  return (
    <>
      <Button variant="secondary" onPress={start} loadingText="Opening Google…">
        Continue with Google
      </Button>
      {error && (
        <p className="auth-alert auth-alert--error" role="alert">
          {error}
        </p>
      )}
    </>
  )
}
