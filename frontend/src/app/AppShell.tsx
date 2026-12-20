import { NavLink, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from '@/modules/auth/useAuth'
import { ErrorBoundary } from './ErrorBoundary'
import { NAV_ITEMS } from './navigation'

/** Layout for every page: header, navigation (signed-in only), the page, and toasts. */
export function AppShell() {
  const { isAuthenticated, profile, signOut } = useAuth()
  const location = useLocation()

  return (
    <div className="shell">
      <header className="shell__header">
        <span className="shell__brand">RoomScanner · Provider Portal</span>
        <NavLink to="/status" className="shell__status-link">
          Backend status
        </NavLink>
        {isAuthenticated && (
          <span className="shell__user">
            {profile?.displayName}
            <button type="button" className="btn btn--secondary" onClick={signOut}>
              Sign out
            </button>
          </span>
        )}
      </header>
      {isAuthenticated && (
        <nav className="shell__nav" aria-label="Main">
          {NAV_ITEMS.map((item) => (
            <NavLink key={item.path} to={item.path}>
              {item.label}
            </NavLink>
          ))}
        </nav>
      )}
      <main className="shell__main">
        {/* key: a crash on one page is cleared when the user navigates away */}
        <ErrorBoundary key={location.pathname}>
          <Outlet />
        </ErrorBoundary>
      </main>
    </div>
  )
}
