# Frontend: Provider Portal web app

React 18 · Vite · TypeScript SPA with headless components (`FE-U01`, `FE-U02`). The structure follows these diagrams:

- `PP_FE_Container.drawio`
- `PP_FE_Component_1_Booking.drawio`
- `PP_FE_Component_2_Headless_DataTable.drawio`

The project is scaffolded in setup step 6 (`npm create vite@latest . -- --template react-ts`, then Redux Toolkit and React Router). Create the folders below after scaffolding.

## Layering rule (from the diagram)

**Module UI never calls the backend.** UI component → module hook (state + calls) → module service → shared HTTP client → API Gateway.

## `src/` structure

```
src/
├── main.tsx                     # entry module: mounts the app
├── app/                         # App shell (layout, error boundary, toasts) + route config (React Router)
├── pages/                       # route-level UI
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
└── shared/
    ├── config/                  # URL config: gateway base URL + API paths per module
    └── http/                    # HTTP client: fetch, Bearer JWE, refresh once on 401, 429/503 retryable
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

`VITE_API_BASE_URL`, `VITE_GOOGLE_CLIENT_ID`, `VITE_CDN_BASE_URL` (see the root `.env.example`).
