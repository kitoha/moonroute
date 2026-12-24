import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError, isTooManyRequests } from '../api/client'
import { type Participant, type RemovalToken, removeParticipant } from '../api/meetings'
import { tooManyRequestsMessage } from './failureMessages'
import { removeParticipantAccess } from './meetingAccess'
import { isMeetingGone, meetingQueryKey } from './useMeeting'

type Removal = { participantId: string; token: RemovalToken }

async function removeOnce(code: string, { participantId, token }: Removal) {
  try {
    await removeParticipant(code, participantId, token)
  } catch (error) {
    if (!isAlreadyRemoved(error)) {
      throw error
    }
  }
  removeParticipantAccess(code, participantId)
}

export function useParticipantRemoval(code: string, onRemoved: () => void) {
  const queryClient = useQueryClient()
  const [candidate, setCandidate] = useState<Participant | null>(null)
  const refreshMeeting = () => queryClient.invalidateQueries({ queryKey: meetingQueryKey(code) })

  const removal = useMutation({
    mutationFn: (target: Removal) => removeOnce(code, target),
    onSuccess: async () => {
      await refreshMeeting()
      setCandidate(null)
      onRemoved()
    },
    onError: async (error) => {
      if (isMeetingGone(error)) {
        await refreshMeeting()
      }
    },
  })

  return {
    candidate,
    isRemoving: removal.isPending,
    failureMessage: removal.error ? removalFailureMessage(removal.error) : null,
    request(participant: Participant) {
      removal.reset()
      setCandidate(participant)
    },
    cancel() {
      setCandidate(null)
    },
    confirm(token: RemovalToken) {
      if (candidate) {
        removal.mutate({ participantId: candidate.id, token })
      }
    },
  }
}

function isAlreadyRemoved(error: unknown) {
  return error instanceof ApiError && error.code === 'PARTICIPANT_NOT_FOUND'
}

function removalFailureMessage(error: Error) {
  if (isTooManyRequests(error)) {
    return tooManyRequestsMessage
  }
  return error instanceof ApiError && error.status === 403
    ? '이 사람을 삭제할 권한이 없어요.'
    : '삭제하지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요.'
}
