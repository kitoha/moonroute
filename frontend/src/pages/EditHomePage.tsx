import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Navigate, useNavigate, useParams } from 'react-router'
import { type ParticipantUpdate, updateParticipant } from '../api/meetings'
import { LoadingScreen } from '../components/LoadingScreen'
import { MeetingLoadFailure } from '../components/MeetingLoadFailure'
import { forgetJoinDraft } from '../lib/joinDraft'
import { findParticipantAccess, readMeetingAccess } from '../lib/meetingAccess'
import { viewsWithoutHomeState } from '../lib/resultEntry'
import { isMeetingGone, meetingQueryKey, useMeeting } from '../lib/useMeeting'
import { useMeetingCode } from '../lib/useMeetingCode'
import { JoinMeeting } from './JoinMeetingPage'

export function EditHomePage() {
  const code = useMeetingCode()
  const { participantId } = useParams()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const meeting = useMeeting(code)
  const entry = findParticipantAccess(readMeetingAccess(code), participantId)

  const updating = useMutation({
    mutationFn: async (update: ParticipantUpdate) => {
      if (entry) {
        await updateParticipant(code, entry, update)
        forgetJoinDraft(entry.id)
      }
    },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: meetingQueryKey(code) })
      await navigate(`/m/${code}`, { replace: true, viewTransition: true })
    },
  })

  const goneError = [updating.error, meeting.error].find(isMeetingGone)
  if (goneError || (meeting.isError && !meeting.data)) {
    return (
      <MeetingLoadFailure
        error={goneError ?? meeting.error}
        isRetrying={meeting.isFetching}
        onRetry={() => meeting.refetch()}
      />
    )
  }
  if (!meeting.data) {
    return <LoadingScreen />
  }
  const participant = meeting.data.participants.find(({ id }) => id === participantId)
  if (!entry || !participant) {
    return <Navigate to={`/m/${code}`} state={viewsWithoutHomeState} replace />
  }
  return (
    <JoinMeeting
      meeting={meeting.data}
      editedParticipant={participant}
      isCalculating={updating.isPending || updating.isSuccess}
      error={updating.error}
      onSubmit={updating.mutate}
    />
  )
}
