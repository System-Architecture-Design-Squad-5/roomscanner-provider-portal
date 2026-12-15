import { useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '@/modules/auth/useAuth'
import { PagePlaceholder } from './PagePlaceholder'
import Button from '@/headless/button/Button'

export function LoginPage() {
  const { signInStub } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: string } | null)?.from ?? '/bookings'

  return (
    <PagePlaceholder title="Sign in" requirements={['PP-LOGIN']} module="auth">
      {/* TODO(PP-LOGIN): replace with the real form (authService.login) and Google sign-in. */}
      <Button
        text='Continue as demo providerasdasd'
        onPress={() => {
          signInStub()
          navigate(from, { replace: true })
        }}
      >
      </Button>
    </PagePlaceholder>
  )
}
