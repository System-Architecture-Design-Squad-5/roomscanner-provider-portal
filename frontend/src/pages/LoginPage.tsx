import { Link, useLocation, useNavigate } from 'react-router-dom'
import { Button } from '@/headless/button'
import { useAuth } from '@/modules/auth/useAuth'
import { PagePlaceholder } from './PagePlaceholder'

export function LoginPage() {
  const { signInStub } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: string } | null)?.from ?? '/bookings'

  return (
    <PagePlaceholder title="Sign in" requirements={['PP-LOGIN']} module="auth">
      {/* TODO(PP-LOGIN): replace with the real form (authService.login) and Google sign-in. */}
      <Button
        onPress={() => {
          signInStub()
          navigate(from, { replace: true })
        }}
      >
        Continue as demo provider
      </Button>
      <p>
        New provider? <Link to="/register">Create account</Link>
      </p>
    </PagePlaceholder>
  )
}
