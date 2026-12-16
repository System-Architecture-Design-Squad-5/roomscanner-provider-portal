import { Button } from '@/headless/button'
import { API_BASE_URL } from '@/shared/config/urls'
import { useServiceStatus } from './useServiceStatus'

/**
 * Smoke test (setup step 9): browser → gateway → Eureka → each service. Public, so it works before
 * sign-in exists. Remove together with the backend ping endpoints.
 */
export function StatusPage() {
  const { statuses, refresh } = useServiceStatus()

  return (
    <section className="page">
      <h1>Backend status</h1>
      <p>
        Each row calls <code>GET &lt;base&gt;/ping</code> through the API gateway at{' '}
        <code>{API_BASE_URL}</code>.
      </p>
      <table className="status-table">
        <thead>
          <tr>
            <th>Service</th>
            <th>Path</th>
            <th>Status</th>
            <th>Instance port</th>
            <th>Trace ID</th>
            <th>Time</th>
          </tr>
        </thead>
        <tbody>
          {statuses.map((s) => (
            <tr key={s.service}>
              <td>{s.service}</td>
              <td>
                <code>{s.path}</code>
              </td>
              <td className={`status status--${s.state}`}>
                {s.state === 'checking' && 'Checking…'}
                {s.state === 'up' && 'UP'}
                {s.state === 'down' && `DOWN (${s.reason})`}
              </td>
              <td>{s.state === 'up' ? s.ping.port : '—'}</td>
              <td>
                <code>{s.state === 'up' ? (s.ping.traceId ?? '—') : '—'}</code>
              </td>
              <td>{s.state === 'checking' ? '—' : `${s.ms} ms`}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <Button variant="secondary" onPress={refresh} loadingText="Checking…">
        Check again
      </Button>
    </section>
  )
}
