import { useQuery } from '@tanstack/react-query'
import { ApiError } from '../api/client'
import { fetchMeeting } from '../api/meetings'

const refreshIntervalMilliseconds = 60_000

export function meetingQueryKey(code: string) {
  return ['meeting', code]
}

type UseMeetingOptions = { refreshes?: boolean }

export function useMeeting(code: string, { refreshes = false }: UseMeetingOptions = {}) {
  return useQuery({
    queryKey: meetingQueryKey(code),
    queryFn: ({ signal }) => fetchMeeting(code, signal),
    retry: (failureCount, error) => failureCount < 1 && !isClientError(error),
    refetchInterval: ({ state }) =>
      refreshes && !isMeetingGone(state.error) ? refreshIntervalMilliseconds : false,
  })
}

export function isMeetingGone(error: unknown) {
  return (
    error instanceof ApiError &&
    (error.status === 404 || error.status === 410) &&
    error.code !== 'PARTICIPANT_NOT_FOUND'
  )
}

function isClientError(error: unknown) {
  return error instanceof ApiError && error.status < 500
}
