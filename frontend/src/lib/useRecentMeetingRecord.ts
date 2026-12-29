import { useEffect } from 'react'
import type { Meeting } from '../api/meetings'
import { readMeetingAccess } from './meetingAccess'
import { isTossScreen } from './platform'
import { forgetMeeting, rememberMeeting } from './recentMeetings'

export function useRecentMeetingRecord(meeting: Meeting) {
  useEffect(() => {
    if (!isTossScreen()) {
      return
    }
    const { ownerToken, participants } = readMeetingAccess(meeting.code)
    if (ownerToken || participants.length > 0) {
      rememberMeeting(meeting)
    } else {
      forgetMeeting(meeting.code)
    }
  }, [meeting])
}
