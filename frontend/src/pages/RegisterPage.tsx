import { useLocation } from 'react-router-dom'
import { RegisterForm } from '@/modules/auth/RegisterForm'
import type { SsoSignUp } from '@/modules/auth/useRegistration'

export function RegisterPage() {
  // Set by the Google callback when the new account is missing details.
  const sso = (useLocation().state as { sso?: SsoSignUp } | null)?.sso
  return <RegisterForm sso={sso} />
}
