import { useState } from 'react'
import { normalizeEmail, validateEmail } from '@/shared/validation/validators'
import { toMessage } from './authErrors'
import { authService } from './authService'

export function useResendActivation(initialEmail = '') {
  const [email, setEmailValue] = useState(initialEmail)
  const [error, setError] = useState<string>()
  const [notice, setNotice] = useState<{ ok: boolean; message: string }>()

  const setEmail = (value: string) => {
    setEmailValue(value)
    setError(undefined)
  }

  const resend = async () => {
    const invalid = validateEmail(email)
    setError(invalid)
    setNotice(undefined)
    if (invalid) return
    try {
      await authService.resendActivation(normalizeEmail(email))
      setNotice({
        ok: true,
        // The backend answers the same when it sends nothing, so the message has to be conditional.
        message:
          'If this account is waiting for activation, a new link is on its way. We send at most ' +
          'one per minute.',
      })
    } catch (failure) {
      setNotice({ ok: false, message: toMessage(failure) })
    }
  }

  return { email, error, notice, setEmail, resend }
}
