import type { ReactNode } from 'react'
import { createBrowserRouter, Navigate, Outlet, type RouteObject } from 'react-router-dom'
import { PasswordResetConfirm, PasswordResetRequest } from '@/modules/auth/PasswordReset'
import { resetConfirmPage, resetRequestPage } from '@/modules/auth/passwordResetService'
import { ActivatePage } from '@/pages/ActivatePage'
import { BookingListPage } from '@/pages/BookingListPage'
import { BranchesPage } from '@/pages/BranchesPage'
import { DiscountsPage } from '@/pages/DiscountsPage'
import { LoginPage } from '@/pages/LoginPage'
import { NotFoundPage } from '@/pages/NotFoundPage'
import { PmsSubscriptionPage } from '@/pages/PmsSubscriptionPage'
import { ProfilePage } from '@/pages/ProfilePage'
import { RatingsPage } from '@/pages/RatingsPage'
import { RegisterPage } from '@/pages/RegisterPage'
import { RoomSearchPage } from '@/pages/RoomSearchPage'
import { RoomsPage } from '@/pages/RoomsPage'
import { SsoCallbackPage } from '@/pages/SsoCallbackPage'
import { PASSWORD_RESET_ENABLED } from '@/shared/config/urls'
import { AppShell } from './AppShell'
import { ProtectedRoute } from './ProtectedRoute'
import { StatusPage } from './status/StatusPage'

const protect = (page: ReactNode) => <ProtectedRoute>{page}</ProtectedRoute>

const passwordResetRoutes: RouteObject[] = PASSWORD_RESET_ENABLED
  ? [
      {
        // Keep recovery outside AppShell so opening a reset link doesn't restore an old session.
        element: (
          <main className="shell__main">
            <Outlet />
          </main>
        ),
        children: [
          { path: resetRequestPage, element: <PasswordResetRequest /> },
          { path: resetConfirmPage, element: <PasswordResetConfirm /> },
        ],
      },
    ]
  : []

export const routes: RouteObject[] = [
  ...passwordResetRoutes,
  {
    element: <AppShell />,
    children: [
      { index: true, element: <Navigate to="/bookings" replace /> },

      // Public
      { path: 'register', element: <RegisterPage /> },
      { path: 'auth/activate', element: <ActivatePage /> }, // link in the activation email
      { path: 'login', element: <LoginPage /> },
      { path: 'sso/callback', element: <SsoCallbackPage /> }, // = GOOGLE_REDIRECT_URI
      { path: 'status', element: <StatusPage /> }, // backend smoke test; remove with the ping endpoints

      // Signed in
      { path: 'profile', element: protect(<ProfilePage />) },
      { path: 'pms', element: protect(<PmsSubscriptionPage />) },
      { path: 'branches', element: protect(<BranchesPage />) },
      { path: 'rooms', element: protect(<RoomsPage />) },
      { path: 'search', element: protect(<RoomSearchPage />) },
      { path: 'bookings', element: protect(<BookingListPage />) },
      { path: 'ratings', element: protect(<RatingsPage />) },
      { path: 'discounts', element: protect(<DiscountsPage />) },

      { path: '*', element: <NotFoundPage /> },
    ],
  },
]

export const createAppRouter = () => createBrowserRouter(routes)
