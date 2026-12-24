export function ResendNotice({ notice }: { notice?: { ok: boolean; message: string } }) {
  if (!notice) return null
  return (
    <p
      className={`auth-alert ${notice.ok ? 'auth-alert--success' : 'auth-alert--error'}`}
      role="status"
    >
      {notice.message}
    </p>
  )
}
