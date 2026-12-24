# Frontend: Provider Portal web app

React 18 · Vite 8 · TypeScript · Redux Toolkit · React Router 7 SPA with headless components (`FE-U01`, `FE-U02`). The structure follows these diagrams:

- `PP_FE_Container.drawio`
- `PP_FE_Component_1_Booking.drawio`
- `PP_FE_Component_2_Headless_DataTable.drawio`

## Commands

Node 22 (`nvm use` reads `.nvmrc`).

| Command | What it does |
|---|---|
| `npm ci` | Install the exact versions from `package-lock.json` |
| `npm run dev` | Dev server on http://localhost:5173 (fixed port: CORS and the Google redirect URI expect it) |
| `npm run build` | Type check (`tsc -b`), then production build in `dist/` |
| `npm run preview` | Serve `dist/` locally |
| `npm run lint` | [oxlint](https://oxc.rs/docs/guide/usage/linter) (the Vite template's linter; rules in `.oxlintrc.json`) |
| `npm test` / `npm run test:watch` | Vitest + Testing Library in jsdom. Tests sit next to the code: `*.test.ts(x)` |
| `npm run format` / `format:check` | Prettier (`.prettierrc.json`) |

Imports use the `@/` alias for `src/`: `import { httpClient } from '@/shared/http/httpClient'`.

`/status` (public, link in the header) pings every service through the gateway: the quickest way to check that the backend is up. It goes away together with the backend ping endpoints.

Sign-in needs account-service, the gateway, Postgres and both Redis instances, with `ACCOUNT_SESSIONS_ENABLED=true`, `GATEWAY_AUTH_ENABLED=true` and a real `JWE_ENCRYPTION_KEY` in the root `.env`. Register at `/register`, then open the activation link in Mailpit (http://localhost:8025). The refresh cookie is `Secure`: Chrome and Firefox accept it on `http://localhost`, Safari does not.

To work on a page without the backend, use **Continue as demo provider** on the login page. It exists only in `npm run dev`, has no access token (pages that load data show an error), and is lost on reload.

## Layering rule (from the diagram)

**Module UI never calls the backend.** UI component → module hook (state + calls) → module service → shared HTTP client → API Gateway.

```ts
// modules/branch/branchService.ts
export const branchService = {
  list: () => httpClient.get<Branch[]>(API_PATHS.branch.branches),
  create: (body: NewBranch) => httpClient.post<Branch>(API_PATHS.branch.branches, body),
}
```

## HTTP client (`shared/http/httpClient.ts`)

| Situation | What happens |
|---|---|
| Every request | JSON body, `Authorization: Bearer <JWE>` if signed in, `credentials: 'include'` (refresh cookie) |
| `401` | One `POST /auth/refresh` (shared by all requests that fail at the same moment), then the request is retried once. Refresh fails → token cleared, profile cleared, user sent to `/login`. Not done for `/auth/login`, `/auth/register`, `/auth/refresh`, `/auth/logout`. |
| `429`, `503` | `RetryableError` with `retryAfterSeconds` from `Retry-After`. Show "try again" rather than a hard error. |
| Other `4xx`/`5xx` | `ApiError` with `code`, `message`, `details` (field errors) and `traceId` from the standard error body |
| No answer | `NetworkError` |

## Headless components

A headless component is a behaviour hook plus a default UI. Use the default (`<Button>`) or spread the hook's props on your own markup (`useButton`). `headless/button/` is the reference example: `onPress` may return a promise, and the button ignores presses until it settles (no double submit).

## `src/` structure

```
src/
├── main.tsx                     # entry module: mounts the app
├── app/                         # App shell (layout, error boundary, toasts) + route config (React Router)
│   ├── AppShell  ErrorBoundary  ToastProvider (useToast)
│   ├── routes.tsx  navigation.ts
│   ├── ProtectedRoute           # signed out → /login, then back to the page
│   └── status/                  # /status smoke-test page (temporary)
├── pages/                       # route-level UI (placeholders until each feature is built)
│   ├── RegisterPage  LoginPage  SsoCallbackPage
│   ├── ProfilePage  PmsSubscriptionPage
│   ├── BranchesPage  RoomsPage  RoomSearchPage
│   ├── BookingListPage          # /bookings (protected)
│   └── RatingsPage  DiscountsPage
├── modules/                     # each module = UI components + one hook + one service
│   ├── auth/                    # useAuth, authService
│   ├── account-profile/         # useAccountProfile, accountProfileService
│   ├── pms-subscription/        # usePmsSubscription, pmsSubscriptionService
│   ├── branch/                  # BranchList, useBranchManagement, branchService
│   ├── room/                    # RoomList, useRoomCatalogue, roomService
│   ├── booking/                 # BookingBoard, BookingDetailDrawer, useBookingWorkflow, bookingService
│   ├── discount/                # DiscountList, PolicyAssignment, useDiscountManagement, discountService
│   └── review/                  # ratings dashboard: useReviews, reviewService
├── headless/                    # behaviour hook + default UI, customised by the caller
│   ├── data-table/              # DataTable, useDataTable
│   ├── dialog/                  # open/close, focus trap, Esc/backdrop, confirm/back footer
│   ├── button/                  # pressed, disabled, loading (blocks double submit)
│   └── image-uploader/          # choose, validate type and size, preview, upload, retry
├── state/                       # Redux global store: saved provider profile (used by auth + account-profile only)
├── shared/
│   ├── config/urls.ts           # URL config: gateway base URL + API paths per module
│   └── http/                    # httpClient, tokenStore (JWE in memory), errors
└── test/setup.ts                # Vitest setup (jest-dom matchers)
```

`src/app/` and `src/pages/` are not named on the diagram. The diagram shows App shell, Route config and Pages as separate boxes outside the modules, so they get their own folders.

## Modules

Every module uses Headless Button.

| Module | Requirements | Headless components used |
|---|---|---|
| auth | `PP-REG`, `PP-LOGIN` | — |
| account-profile | `PP-PROFILE` | ImageUploader (logo) |
| pms-subscription | `PP-PMS-S01`, `PP-PMS-S02` | Dialog. Redirects to Stripe Checkout. |
| branch | `PP-ROOM-S01` | DataTable, Dialog |
| room | `PP-ROOM-S02`–`S06`, `M01`, provider search, partner rooms via PMS | DataTable (`rowTemplate`), ImageUploader, Dialog |
| booking | `PP-ROOM-M02`, `PP-BOOK`, `PP-MONEY-U01` | DataTable (selectable), Dialog |
| discount | `PP-DISCOUNT-S01`, `S02` | DataTable (`cellTemplate`), Dialog |
| review | ratings and comments | DataTable |

## Session

The access token (JWE) is kept in memory only. The refresh token is an HttpOnly cookie set by the backend. Never store tokens in `localStorage`.

## Environment

Vite reads the **repo-root** `.env` (`envDir: '..'` in `vite.config.ts`); there is no `frontend/.env`. Only `VITE_*` variables reach the browser, so never put a secret in one.

| Variable | Example | Used for |
|---|---|---|
| `VITE_API_BASE_URL` | `http://localhost:8080` | API Gateway; every backend call |
| `VITE_CDN_BASE_URL` | `http://localhost:9000/pp-images` | Room and logo images |

Restart `npm run dev` after changing `.env`.
