import { useQuery } from '@tanstack/react-query'
import { ApiError } from '../api/client'
import { fetchMeeting } from '../api/meetings'

export function meetingQueryKey(code: string) {
  return ['meeting', code]
}

export function useMeeting(code: string) {
  return useQuery({
    queryKey: meetingQueryKey(code),
    queryFn: ({ signal }) => fetchMeeting(code, signal),
    retry: (failureCount, error) => failureCount < 1 && !isClientError(error),
  })
}

export function isMeetingGone(error: unknown) {
  return error instanceof ApiError && (error.status === 404 || error.status === 410)
}

function isClientError(error: unknown) {
  return error instanceof ApiError && error.status < 500
}
