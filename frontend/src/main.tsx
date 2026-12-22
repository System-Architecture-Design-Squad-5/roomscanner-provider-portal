import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { Provider } from 'react-redux'
import { RouterProvider } from 'react-router-dom'
import { createAppRouter } from '@/app/routes'
import { ToastProvider } from '@/app/ToastProvider'
import { store } from '@/state/store'
import './index.css'
import Room from './modules/room/component/Room'
import Branch from './modules/branch/component/Branch'

const router = createAppRouter()

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    {/* <Provider store={store}>
      <ToastProvider>
        <RouterProvider router={router} />
      </ToastProvider>
    </Provider> */}

    {/* <Room></Room> */}
    <Branch onViewRooms={(_branchId: string) => {}}></Branch>
  </StrictMode>,
)
