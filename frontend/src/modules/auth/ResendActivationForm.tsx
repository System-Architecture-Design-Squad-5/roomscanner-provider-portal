import { Button } from '@/headless/button'
import { TextField } from '@/shared/form/FormField'
import { ResendNotice } from './ResendNotice'
import { useResendActivation } from './useResendActivation'

/** For someone without a working link: asks for a new one by email address. */
export function ResendActivationForm() {
  const { email, error, notice, setEmail, resend } = useResendActivation()

  return (
    <form noValidate onSubmit={(event) => event.preventDefault()}>
      <TextField
        label="Email"
        type="email"
        autoComplete="email"
        required
        value={email}
        error={error}
        onChange={(event) => setEmail(event.target.value)}
      />
      <ResendNotice notice={notice} />
      <Button type="submit" onPress={resend} loadingText="Sending…">
        Send a new link
      </Button>
    </form>
  )
}
