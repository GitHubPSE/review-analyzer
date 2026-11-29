import { createBrowserRouter } from 'react-router'
import { Layout } from '@/components/layout/Layout'
import { GameDetailPage } from '@/pages/GameDetailPage'
import { GameListPage } from '@/pages/GameListPage'
import { NotFoundPage } from '@/pages/NotFoundPage'
import { RouteErrorPage } from '@/pages/RouteErrorPage'

export const router = createBrowserRouter([
  {
    element: <Layout />,
    errorElement: <RouteErrorPage />,
    children: [
      { index: true, element: <GameListPage /> },
      { path: 'games/:gameId', element: <GameDetailPage /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
])
