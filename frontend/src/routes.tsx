import type { RouteObject } from 'react-router'
import { AppLayout } from './components/AppLayout'
import { CreateMeetingPage } from './pages/CreateMeetingPage'
import { EditHomePage } from './pages/EditHomePage'
import { EditMeetingPage } from './pages/EditMeetingPage'
import { HomePage } from './pages/HomePage'
import { HowItWorksPage } from './pages/HowItWorksPage'
import { JoinMeetingPage } from './pages/JoinMeetingPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { PrivacyPage } from './pages/PrivacyPage'
import { ResultPage } from './pages/ResultPage'
import { ShareMeetingPage } from './pages/ShareMeetingPage'

export const routes: RouteObject[] = [
  {
    element: <AppLayout />,
    children: [
      { path: '/', element: <HomePage /> },
      { path: '/new', element: <CreateMeetingPage /> },
      { path: '/how-it-works', element: <HowItWorksPage /> },
      { path: '/privacy', element: <PrivacyPage /> },
      { path: '/m/:code/share', element: <ShareMeetingPage /> },
      { path: '/m/:code/edit', element: <EditMeetingPage /> },
      { path: '/m/:code/join', element: <JoinMeetingPage /> },
      { path: '/m/:code/participants/:participantId/edit', element: <EditHomePage /> },
      { path: '/m/:code', element: <ResultPage /> },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]
