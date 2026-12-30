import type { IncomingMessage, ServerResponse } from 'node:http'
import type { Plugin } from 'vite'

type SamplePlace = { name: string; description: string; label: string; lat: number; lng: number }
type SampleLeg = {
  type: 'SUBWAY' | 'BUS'
  line: string
  from: string
  to: string
  departAt: string
  arriveAt: string
}
type SampleOption = {
  type: 'LAST_RESORT' | 'LATER_BUS' | 'NIGHT_BUS'
  deadlineAt: string
  arriveAt: string
  legs: SampleLeg[]
}
type SampleParticipant = {
  id: string
  nickname: string
  homeLabel: string
  status: string
  deadlineAt: string | null
  arriveAt: string | null
  hasEstimate: boolean
  route: { legs: SampleLeg[]; remainingMeters: number | null } | null
  otherOptions: SampleOption[]
}
type SampleMeeting = {
  code: string
  title: string
  placeName: string
  meetDate: string
  participants: SampleParticipant[]
}
type SampleAnswer = { status: number; body?: unknown }

export const sampleMeetingCode = 'sample01'

const minute = 60_000
const day = 24 * 60 * minute
const koreanOffset = 9 * 60 * minute

const samplePlaces = [
  ['강남역', '2호선 · 신분당선'],
  ['정발산역', '3호선'],
  ['노원역', '4호선 · 7호선'],
  ['정자역', '신분당선 · 수인분당선'],
  ['잠실역', '2호선 · 8호선'],
  ['홍대입구역', '2호선 · 공항철도'],
  ['부평역', '1호선 · 인천 1호선'],
  ['평창동주민센터', '버스 정류장'],
].map(
  ([name = '', description = ''], index): SamplePlace => ({
    name,
    description,
    label: name,
    lat: 37.5 + index / 100,
    lng: 127 + index / 100,
  }),
)

export function createSampleApi(now = () => Date.now()) {
  const meetings = new Map<string, SampleMeeting>()
  const today = new Date(now() + koreanOffset).toISOString().slice(0, 10)
  let createdCount = 0

  meetings.set(sampleMeetingCode, {
    code: sampleMeetingCode,
    title: '강남역 송년회',
    placeName: '강남역',
    meetDate: today,
    participants: [
      doneParticipant('sample-1', '민지', '정발산역', today, 23 * 60 + 12, '3호선'),
      {
        ...doneParticipant('sample-2', '준호', '평창동주민센터', today, 23 * 60 + 30, '110B'),
        hasEstimate: true,
      },
      {
        ...doneParticipant('sample-3', '서연', '부평역', today, 24 * 60 + 5, '1호선'),
        status: 'PARTIAL',
      },
      emptyParticipant('sample-4', '도윤', '강남역', 'WALKABLE'),
      emptyParticipant('sample-5', '하은', '일산역', 'UNSUPPORTED'),
    ],
  })

  function answer(method: string, path: string, body: Record<string, unknown>): SampleAnswer {
    if (method === 'POST' && path === '/api/places/search') {
      const query = String(body.query ?? '')
      return {
        status: 200,
        body: { places: samplePlaces.filter(({ name }) => name.includes(query)) },
      }
    }
    if (method === 'POST' && path === '/api/meetings') {
      createdCount += 1
      const code = `made${String(createdCount).padStart(4, '0')}`
      const place = body.place as { name: string }
      meetings.set(code, {
        code,
        title: String(body.title),
        placeName: place.name,
        meetDate: String(body.meetDate),
        participants: [],
      })
      return { status: 201, body: { code, ownerToken: `owner-${code}` } }
    }

    const [, , , code = '', resource, participantId] = path.split('/')
    const meeting = meetings.get(code)
    if (!meeting) {
      return { status: 404, body: { status: 404, code: 'MEETING_NOT_FOUND' } }
    }
    if (method === 'GET' && !resource) {
      return { status: 200, body: describeMeeting(meeting) }
    }
    if (method === 'PATCH' && !resource) {
      const place = body.place as { name: string } | undefined
      meeting.title = String(body.title)
      meeting.placeName = place?.name ?? meeting.placeName
      meeting.meetDate = String(body.meetDate ?? meeting.meetDate)
      return { status: 200, body: describeMeeting(meeting) }
    }
    if (method === 'DELETE' && !resource) {
      meetings.delete(code)
      return { status: 204 }
    }
    if (method === 'POST' && resource === 'timetable') {
      return { status: 204 }
    }
    if (method === 'POST' && resource === 'participants') {
      const home = body.home as { label: string }
      const order = meeting.participants.length
      const id = `${code}-${now()}-${order}`
      const participant = doneParticipant(
        id,
        String(body.nickname),
        home.label,
        meeting.meetDate,
        23 * 60 + 20 + order * 7,
        '2호선',
      )
      meeting.participants.push(participant)
      return { status: 201, body: { participantId: id, editToken: `edit-${id}`, participant } }
    }
    if (method === 'PATCH' && resource === 'participants') {
      const index = meeting.participants.findIndex(({ id }) => id === participantId)
      const current = meeting.participants[index]
      if (!current) {
        return { status: 404, body: { status: 404, code: 'PARTICIPANT_NOT_FOUND' } }
      }
      const home = body.home as { label: string } | undefined
      const moved = home
        ? doneParticipant(
            current.id,
            current.nickname,
            home.label,
            meeting.meetDate,
            23 * 60 + 20 + index * 7,
            '2호선',
          )
        : current
      const participant = { ...moved, nickname: String(body.nickname) }
      meeting.participants[index] = participant
      return { status: 200, body: participant }
    }
    if (method === 'DELETE' && resource === 'participants') {
      meeting.participants = meeting.participants.filter(({ id }) => id !== participantId)
      return { status: 204 }
    }
    return { status: 404, body: { status: 404, code: 'NOT_FOUND' } }
  }

  return { answer }
}

export function sampleApi(isEnabled: boolean): Plugin {
  return {
    name: 'sample-api',
    apply: (_, { command }) => isEnabled && command === 'serve',
    configureServer({ middlewares }) {
      const api = createSampleApi()
      middlewares.use((request, response, next) => {
        const path = request.url?.split('?')[0] ?? ''
        if (!path.startsWith('/api/')) {
          next()
          return
        }
        readBody(request)
          .then((body) => send(response, api.answer(request.method ?? 'GET', path, body)))
          .catch(next)
      })
    },
  }
}

async function readBody(request: IncomingMessage): Promise<Record<string, unknown>> {
  let text = ''
  for await (const chunk of request) {
    text += chunk
  }
  return text ? JSON.parse(text) : {}
}

function send(response: ServerResponse, { status, body }: SampleAnswer) {
  response.statusCode = status
  if (body === undefined) {
    response.end()
    return
  }
  response.setHeader('Content-Type', 'application/json; charset=utf-8')
  response.end(JSON.stringify(body))
}

function describeMeeting(meeting: SampleMeeting) {
  const deadlines = meeting.participants.flatMap(({ deadlineAt }) => deadlineAt ?? []).sort()
  return {
    ...meeting,
    dayType: 'WEEKDAY',
    expiresAt: new Date(koreanMidnight(meeting.meetDate) + 3 * day).toISOString(),
    endAt: deadlines[0] ?? null,
    participantCount: meeting.participants.length,
    calculatedCount: deadlines.length,
  }
}

function doneParticipant(
  id: string,
  nickname: string,
  homeLabel: string,
  meetDate: string,
  deadlineMinutes: number,
  line: string,
): SampleParticipant {
  const at = (minutes: number) =>
    new Date(koreanMidnight(meetDate) + minutes * minute).toISOString()
  const type = line.endsWith('호선') ? 'SUBWAY' : 'BUS'
  const to = homeLabel.replace(/역$/, '')
  return {
    id,
    nickname,
    homeLabel,
    status: 'DONE',
    deadlineAt: at(deadlineMinutes),
    arriveAt: at(deadlineMinutes + 68),
    hasEstimate: false,
    route: {
      legs: [
        {
          type,
          line,
          from: '강남',
          to,
          departAt: at(deadlineMinutes + 9),
          arriveAt: at(deadlineMinutes + 60),
        },
      ],
      remainingMeters: null,
    },
    otherOptions: [
      {
        type: 'NIGHT_BUS',
        deadlineAt: at(deadlineMinutes + 50),
        arriveAt: at(deadlineMinutes + 160),
        legs: [],
      },
    ],
  }
}

function emptyParticipant(
  id: string,
  nickname: string,
  homeLabel: string,
  status: string,
): SampleParticipant {
  return {
    id,
    nickname,
    homeLabel,
    status,
    deadlineAt: null,
    arriveAt: null,
    hasEstimate: false,
    route: null,
    otherOptions: [],
  }
}

function koreanMidnight(date: string) {
  return Date.parse(`${date}T00:00:00+09:00`)
}
