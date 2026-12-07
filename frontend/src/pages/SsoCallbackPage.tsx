import { PagePlaceholder } from './PagePlaceholder'

export function SsoCallbackPage() {
  return (
    <PagePlaceholder title="Signing in with Google" requirements={['PP-LOGIN']} module="auth" />
  )
}
