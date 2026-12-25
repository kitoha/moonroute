import type { RouteObject } from 'react-router'
import { AppLayout } from './components/AppLayout'
import { CreateMeetingPage } from './pages/CreateMeetingPage'
import { HomePage } from './pages/HomePage'
import { JoinMeetingPage } from './pages/JoinMeetingPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { ShareMeetingPage } from './pages/ShareMeetingPage'

export const routes: RouteObject[] = [
  {
    element: <AppLayout />,
    children: [
      { path: '/', element: <HomePage /> },
      { path: '/new', element: <CreateMeetingPage /> },
      { path: '/m/:code/share', element: <ShareMeetingPage /> },
      { path: '/m/:code/join', element: <JoinMeetingPage /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]
