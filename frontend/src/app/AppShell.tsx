import { NavLink, Outlet, useLocation } from 'react-router-dom'
import { Button } from '@/headless/button'
import { logoSrc } from '@/modules/account-profile/accountProfileService'
import { useAuth, useSessionRestore } from '@/modules/auth/useAuth'
import { initials } from '@/shared/format/initials'
import { ErrorBoundary } from './ErrorBoundary'
import { Icon } from './Icon'
import { NAV_ITEMS } from './navigation'
import { useToast } from './toastContext'

/** Layout for every page: header, navigation (signed-in only), the page, and toasts. */
export function AppShell() {
  const { isAuthenticated, profile, signOut } = useAuth()
  const toast = useToast()
  const location = useLocation()
  useSessionRestore()
  const logo = logoSrc(profile?.logoUrl)

  const handleSignOut = async () => {
    try {
      await signOut()
    } catch {
      toast.show('Could not sign you out. You are still signed in, please try again.', 'error')
    }
  }

  return (
    <div className="shell">
      <header className="shell__header">
        <span className="shell__brand">
          <Icon name="brand" size={28} />
          RoomScanner
        </span>
        <NavLink to="/status" className="shell__status-link">
          Backend status
        </NavLink>
        {isAuthenticated && (
          <span className="shell__user">
            {logo ? (
              <img className="shell__avatar" src={logo} alt="" />
            ) : (
              <span className="shell__avatar" aria-hidden="true">
                {initials(profile?.displayName)}
              </span>
            )}
            <span className="shell__name">{profile?.displayName}</span>
            <Button
              variant="secondary"
              className="shell__signout"
              aria-label="Sign out"
              title="Sign out"
              onPress={handleSignOut}
            >
              <Icon name="out" size={17} />
            </Button>
          </span>
        )}
      </header>
      {isAuthenticated && (
        <nav className="shell__nav" aria-label="Main">
          {NAV_ITEMS.map((item) => (
            <NavLink key={item.path} to={item.path}>
              <Icon name={item.icon} />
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
