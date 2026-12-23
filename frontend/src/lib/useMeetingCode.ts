import { useParams } from 'react-router'

export function useMeetingCode() {
  const { code } = useParams()
  if (!code) {
    throw new Error('Meeting code is missing from the route')
  }
  return code
}
