import { act, fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import type { Meeting, Participant } from '../api/meetings'
import { connectionFailure, problem, stubApi } from '../test/fakeApi'
import { meetingWith, participantWith } from '../test/fixtures'
import { renderApp } from '../test/renderApp'

const code = 'k3x9q2ab'
const meetingUrl = `GET /api/meetings/${code}`
const viewWithoutHome = { pathname: `/m/${code}`, state: { viewsWithoutHome: true } }

const minji = participantWith()
const jihun = participantWith({
  id: 'p-jihun',
  nickname: '지훈',
  homeLabel: '잠실역',
  deadlineAt: '2026-12-23T15:17:00Z',
  arriveAt: '2026-12-23T15:50:00Z',
})
const partialMinsu = participantWith({
  id: 'p-minsu',
  nickname: '민수',
  status: 'PARTIAL',
  route: { legs: minji.route?.legs ?? [], remainingMeters: 3000 },
})
const withoutRoute = { deadlineAt: null, arriveAt: null, route: null }
const unsupportedSeoyeon = participantWith({
  id: 'p-seoyeon',
  nickname: '서연',
  status: 'UNSUPPORTED',
  ...withoutRoute,
})
const walkingHaneul = participantWith({
  id: 'p-haneul',
  nickname: '하늘',
  homeLabel: '역삼동',
  status: 'WALKABLE',
  ...withoutRoute,
})
const walkingSora = { ...walkingHaneul, id: 'p-sora', nickname: '소라' }

function meetingOf(...participants: Participant[]): Meeting {
  const calculated = participants.filter(({ deadlineAt }) => deadlineAt)
  return meetingWith({
    participants,
    participantCount: participants.length,
    calculatedCount: calculated.length,
    endAt: calculated[0]?.deadlineAt ?? null,
  })
}

function serve(...participants: Participant[]) {
  return stubApi({ [meetingUrl]: () => Response.json(meetingOf(...participants)) })
}

function storeAccess(access: { ownerToken?: string; participants: object[] }) {
  localStorage.setItem(`moonroute:${code}`, JSON.stringify(access))
}

const headline = () => screen.findByRole('heading', { level: 1 })

async function rowOf(text: string) {
  const list = await screen.findByRole('region', { name: '참석자 막차' })
  const row = within(list)
    .getAllByRole('listitem')
    .find((item) => item.textContent?.includes(text))
  if (!row) {
    throw new Error(`No row with ${text}`)
  }
  return within(row)
}

describe('headline', () => {
  test('says everyone can take the last train when all are done', async () => {
    serve(minji, jihun)
    renderApp(viewWithoutHome)
    expect(await headline()).toHaveTextContent(
      '23:12에 일어나야 입력한 2명 모두 막차를 탈 수 있어요',
    )
  })

  test('speaks naturally when one person has entered', async () => {
    serve(minji)
    renderApp(viewWithoutHome)
    expect(await headline()).toHaveTextContent('23:12에 일어나야 막차를 탈 수 있어요')
  })

  test('explains who can only reach a station', async () => {
    serve(partialMinsu, jihun)
    renderApp(viewWithoutHome)
    expect(await headline()).toHaveTextContent('23:12에는 일어나야 해요')
    expect(
      screen.getByText(
        '민수 님은 정발산역까지만 갈 수 있어요. 집까지 3km는 버스나 택시를 확인하세요.',
      ),
    ).toBeInTheDocument()
    expect(document.body).not.toHaveTextContent('모두')
  })

  test('names the people left out of the calculation', async () => {
    serve(minji, partialMinsu, unsupportedSeoyeon)
    renderApp(viewWithoutHome)
    expect(await headline()).toHaveTextContent('23:12 · 3명 중 2명 기준이에요')
    expect(screen.getByText('서연 님은 막차를 계산하지 못해 빠졌어요.')).toBeInTheDocument()
    expect(screen.getByText(/민수 님은 정발산역까지만/)).toBeInTheDocument()
    expect(document.body).not.toHaveTextContent('모두')
  })

  test.each([{ participants: [] }, { participants: [unsupportedSeoyeon] }])(
    'shows no time when nothing is calculated',
    async ({ participants }) => {
      serve(...participants)
      renderApp(viewWithoutHome)
      expect(await headline()).toHaveTextContent('아직 계산할 수 있는 막차가 없어요')
      expect(document.body).not.toHaveTextContent('모두')
    },
  )

  test('leaves out people who can walk home', async () => {
    serve(minji, jihun, walkingHaneul)
    renderApp(viewWithoutHome)
    expect(await headline()).toHaveTextContent(
      '23:12에 일어나야 막차가 필요한 2명 모두 막차를 탈 수 있어요',
    )
    expect(screen.getByText('하늘 님은 걸어서 갈 수 있어서 빼고 계산했어요.')).toBeInTheDocument()
    const row = await rowOf('역삼동')
    expect(row.getByText('걸어서 갈 수 있어요')).toBeInTheDocument()
    expect(row.queryByRole('link')).not.toBeInTheDocument()
  })

  test('tells walkers apart from people left out of the calculation', async () => {
    serve(minji, unsupportedSeoyeon, walkingHaneul)
    renderApp(viewWithoutHome)
    expect(await headline()).toHaveTextContent('23:12 · 막차가 필요한 2명 중 1명 기준이에요')
    expect(screen.getByText('서연 님은 막차를 계산하지 못해 빠졌어요.')).toBeInTheDocument()
    expect(document.body).not.toHaveTextContent('모두')
  })

  test.each([
    { participants: [walkingHaneul], sentence: '집까지 걸어서 갈 수 있어요' },
    {
      participants: [walkingHaneul, walkingSora],
      sentence: '입력한 2명 모두 걸어서 갈 수 있어요',
    },
  ])('needs no end time when everyone walks', async ({ participants, sentence }) => {
    serve(...participants)
    renderApp(viewWithoutHome)
    expect(await headline()).toHaveTextContent(sentence)
    expect(screen.getByText('막차 시각에 맞추지 않아도 돼요.')).toBeInTheDocument()
  })

  test('does not say everyone walks when someone is not calculated', async () => {
    serve(unsupportedSeoyeon, walkingHaneul)
    renderApp(viewWithoutHome)
    expect(await headline()).toHaveTextContent('아직 계산할 수 있는 막차가 없어요')
    expect(document.body).not.toHaveTextContent('모두')
  })

  test('marks an end time after midnight', async () => {
    serve(jihun)
    renderApp(viewWithoutHome)
    expect(await headline()).toHaveTextContent('다음 날 00:17에 일어나야 막차를 탈 수 있어요')
  })
})

describe('participant list', () => {
  test('shows the trip of each person and highlights who leaves first', async () => {
    serve(minji, jihun)
    renderApp(viewWithoutHome)
    const first = await rowOf('민지')
    expect(first.getByText('가장 먼저')).toBeInTheDocument()
    expect(first.getByText('정발산역 · 3호선 · 환승 없음')).toBeInTheDocument()
    expect(first.getByText(/1시간 19분 걸려요 · 다음 날 00:31 집 도착 예상/)).toBeInTheDocument()
    expect(first.getByText(/교대역 23:20 → 정발산역 다음 날 00:25/)).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /지도/ })).not.toBeInTheDocument()
    const second = await rowOf('지훈')
    expect(second.queryByText('가장 먼저')).not.toBeInTheDocument()
    expect(second.getByText('00:17')).toBeInTheDocument()
    expect(second.getByText('다음 날')).toBeInTheDocument()
  })

  test.each([
    { status: 'UNSUPPORTED', message: '아직 지원하지 않는 지역이나 노선이에요' },
    { status: 'NO_ROUTE', message: '탈 수 있는 막차를 찾지 못했어요' },
    { status: 'FAILED', message: '막차를 계산하지 못했어요. 다시 입력해 보세요' },
  ] as const)('explains the $status status', async ({ status, message }) => {
    serve(minji, participantWith({ id: 'p-x', nickname: '하늘', status, ...withoutRoute }))
    renderApp(viewWithoutHome)
    const row = await rowOf('하늘')
    expect(row.getByText(message)).toBeInTheDocument()
    expect(row.queryByRole('link')).not.toBeInTheDocument()
  })

  test('explains a partial route without calling it home', async () => {
    serve(partialMinsu)
    renderApp(viewWithoutHome)
    const row = await rowOf('1시간 13분')
    expect(row.getByText('정발산역까지만 갈 수 있어요')).toBeInTheDocument()
    expect(row.getByText(/다음 날 00:25 정발산역 도착 예상/)).toBeInTheDocument()
  })

  test('marks estimated bus times', async () => {
    serve(participantWith({ hasEstimate: true }))
    renderApp(viewWithoutHome)
    expect(await screen.findByText('버스 포함 · 오차 있음')).toBeInTheDocument()
  })

  test('folds later ways to go home', async () => {
    serve(
      participantWith({
        otherOptions: [
          {
            type: 'LAST_RESORT',
            deadlineAt: '2026-12-23T14:20:00Z',
            arriveAt: '2026-12-23T17:00:00Z',
            legs: [],
          },
        ],
      }),
    )
    renderApp(viewWithoutHome)
    const summary = await screen.findByText('더 늦게 가는 방법: 23:20 출발 · 2시간 40분')
    expect(summary.closest('details')).not.toHaveAttribute('open')
    expect(screen.getByText('최후의 방법')).toBeInTheDocument()
    expect(await headline()).toHaveTextContent('23:12')
  })

  test('shows the disclaimer and no unsupported promises', async () => {
    serve(minji)
    renderApp(viewWithoutHome)
    expect(
      await screen.findByText(
        '막차 시각은 참고용이에요. 출발 전에 지도 앱에서 한 번 더 확인하세요.',
      ),
    ).toBeInTheDocument()
    expect(document.body).not.toHaveTextContent(/실시간|다시 알리기|명 남음|카카오톡|결과 카드/)
  })
})

describe('meeting day', () => {
  afterEach(() => vi.useRealTimers())

  test.each([
    { now: '2026-12-24T04:59:00+09:00', isPast: false },
    { now: '2026-12-24T05:00:00+09:00', isPast: true },
  ])('marks a past meeting after the last trains have run at $now', async ({ now, isPast }) => {
    vi.useFakeTimers({ shouldAdvanceTime: true, now: new Date(now) })
    serve(minji)
    renderApp(viewWithoutHome)
    await headline()
    expect(screen.queryAllByText('지난 모임이에요')).toHaveLength(isPast ? 1 : 0)
  })
})

describe('entry', () => {
  test('asks for a home first when this browser has not entered one', async () => {
    serve(minji)
    const router = renderApp(`/m/${code}`)
    expect(await screen.findByRole('heading', { name: '집이 어디예요?' })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe(`/m/${code}/join`)
    await userEvent.click(screen.getByRole('link', { name: '입력 없이 결과 보기' }))
    expect(await headline()).toHaveTextContent('23:12')
  })

  test('opens the result and shows my last train after entering', async () => {
    storeAccess({ participants: [{ id: 'p-jihun', editToken: 'edit' }] })
    serve(minji, jihun)
    renderApp(`/m/${code}`)
    const ownTrain = within(await screen.findByRole('region', { name: '내 막차' }))
    expect(ownTrain.getByRole('heading', { name: '내 막차 · 지훈' })).toBeInTheDocument()
    const ownRow = await rowOf('(나)')
    expect(ownRow.getByText('지훈')).toBeInTheDocument()
    expect(ownRow.getByRole('link', { name: '지훈 수정' })).toHaveAttribute(
      'href',
      `/m/${code}/participants/p-jihun/edit`,
    )
    expect(ownRow.queryByText(/교대역 23:20/)).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: '참석자 추가' })).toHaveAttribute(
      'href',
      `/m/${code}/join`,
    )
  })

  test('does not guess who I am after entering for several people', async () => {
    storeAccess({
      participants: [
        { id: 'p-jihun', editToken: 'a' },
        { id: 'p-minji', editToken: 'b' },
      ],
    })
    serve(minji, jihun)
    renderApp(`/m/${code}`)
    expect(await screen.findAllByText('(내가 입력)')).toHaveLength(2)
    expect(screen.queryByRole('region', { name: '내 막차' })).not.toBeInTheDocument()
  })
})

describe('removal', () => {
  function serveRemovable(respondToRemoval: () => Response) {
    let participants = [minji, jihun]
    const requests = stubApi({
      [meetingUrl]: () => Response.json(meetingOf(...participants)),
      [`DELETE /api/meetings/${code}/participants/p-jihun`]: () => {
        const response = respondToRemoval()
        if (response.ok || response.status === 404) {
          participants = [minji]
        }
        return response
      },
    })
    return () => requests.filter(({ method }) => method === 'DELETE')
  }

  const askToRemove = async () =>
    userEvent.click(await screen.findByRole('button', { name: '지훈 삭제' }))
  const confirmRemoval = () => userEvent.click(screen.getByRole('button', { name: '삭제하기' }))

  test('offers no removal to other people', async () => {
    serve(minji, jihun)
    renderApp(viewWithoutHome)
    await headline()
    expect(screen.queryByRole('button', { name: /삭제$/ })).not.toBeInTheDocument()
  })

  test('removes my own entry only after confirming', async () => {
    storeAccess({ participants: [{ id: 'p-jihun', editToken: 'edit' }] })
    const removals = serveRemovable(() => new Response(null, { status: 204 }))
    renderApp(`/m/${code}`)
    await askToRemove()
    expect(screen.getByRole('dialog', { name: '지훈 님을 삭제할까요?' })).toBeInTheDocument()
    const cancelButton = screen.getByRole('button', { name: '취소' })
    expect(cancelButton).toHaveFocus()
    await userEvent.click(cancelButton)
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(removals()).toHaveLength(0)
    expect(screen.queryByRole('button', { name: '민지 삭제' })).not.toBeInTheDocument()

    await askToRemove()
    await confirmRemoval()
    await waitFor(() => expect(screen.queryByText('지훈')).not.toBeInTheDocument())
    expect(removals()).toHaveLength(1)
    expect(removals()[0]?.headers.get('X-Edit-Token')).toBe('edit')
    expect(removals()[0]?.headers.has('X-Owner-Token')).toBe(false)
    expect(JSON.parse(localStorage.getItem(`moonroute:${code}`) ?? '')).toEqual({
      participants: [],
    })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: '참석자 막차' })).toHaveFocus()
    expect(screen.getByRole('link', { name: '집 입력하기' })).toBeInTheDocument()
  })

  test('lets the host remove anyone', async () => {
    storeAccess({ ownerToken: 'owner', participants: [] })
    const removals = serveRemovable(() => new Response(null, { status: 204 }))
    renderApp(viewWithoutHome)
    expect(await screen.findByRole('button', { name: '민지 삭제' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: '민지 수정' })).not.toBeInTheDocument()
    await askToRemove()
    await confirmRemoval()
    await waitFor(() => expect(screen.queryByText('지훈')).not.toBeInTheDocument())
    expect(removals()[0]?.headers.get('X-Owner-Token')).toBe('owner')
  })

  test('treats an already removed person as removed', async () => {
    storeAccess({ ownerToken: 'owner', participants: [] })
    serveRemovable(() => problem(404, 'PARTICIPANT_NOT_FOUND'))
    renderApp(viewWithoutHome)
    await askToRemove()
    await confirmRemoval()
    await waitFor(() => expect(screen.queryByText('지훈')).not.toBeInTheDocument())
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  test.each([
    { status: 403, errorCode: 'FORBIDDEN', message: '이 사람을 삭제할 권한이 없어요.' },
    { status: 500, errorCode: 'UNKNOWN', message: /삭제하지 못했어요/ },
  ])('keeps the person when removal fails with $status', async (failure) => {
    storeAccess({ ownerToken: 'wrong', participants: [] })
    serveRemovable(() => problem(failure.status, failure.errorCode))
    renderApp(viewWithoutHome)
    await askToRemove()
    await confirmRemoval()
    expect(await screen.findByRole('alert')).toHaveTextContent(failure.message)
    expect(screen.getByText('지훈')).toBeInTheDocument()
  })
})

describe('refresh', () => {
  let visibility: DocumentVisibilityState

  beforeEach(() => {
    vi.useFakeTimers({ shouldAdvanceTime: true })
    visibility = 'visible'
    vi.spyOn(document, 'visibilityState', 'get').mockImplementation(() => visibility)
  })

  afterEach(() => {
    vi.useRealTimers()
    vi.restoreAllMocks()
  })

  const passSeconds = (seconds: number) => act(() => vi.advanceTimersByTimeAsync(seconds * 1000))

  async function changeVisibility(next: DocumentVisibilityState) {
    visibility = next
    await act(async () => {
      fireEvent(document, new Event('visibilitychange', { bubbles: true }))
    })
  }

  test('shows a new person within a minute', async () => {
    let participants = [jihun]
    stubApi({ [meetingUrl]: () => Response.json(meetingOf(...participants)) })
    renderApp(viewWithoutHome)
    await headline()
    participants = [minji, jihun]
    await passSeconds(60)
    expect(await headline()).toHaveTextContent('23:12에 일어나야 입력한 2명 모두')
  })

  test('refreshes right away when asked', async () => {
    let participants = [jihun]
    stubApi({ [meetingUrl]: () => Response.json(meetingOf(...participants)) })
    renderApp(viewWithoutHome)
    await headline()
    participants = [minji, jihun]
    await userEvent.click(screen.getByRole('button', { name: /새로고침/ }))
    await waitFor(async () => expect(await headline()).toHaveTextContent('23:12에 일어나야'))
  })

  test('tells how old the result is when it cannot be refreshed', async () => {
    let isServerUp = true
    stubApi({
      [meetingUrl]: () => (isServerUp ? Response.json(meetingOf(minji)) : problem(429, 'TOO_MANY')),
    })
    renderApp(viewWithoutHome)
    await headline()
    expect(screen.getByRole('button', { name: '새로고침, 방금 갱신' })).toBeInTheDocument()
    isServerUp = false
    await passSeconds(130)
    expect(screen.getByRole('button', { name: '새로고침, 2분 전 갱신' })).toBeInTheDocument()
  })

  test('stops while the page is hidden and refreshes on return', async () => {
    const requests = serve(minji)
    renderApp(viewWithoutHome)
    await headline()
    await changeVisibility('hidden')
    const countWhenHidden = requests.length
    await passSeconds(180)
    expect(requests).toHaveLength(countWhenHidden)
    await changeVisibility('visible')
    expect(requests).toHaveLength(countWhenHidden + 1)
  })

  test('keeps the last result when a refresh fails', async () => {
    let isServerUp = true
    stubApi({
      [meetingUrl]: () => (isServerUp ? Response.json(meetingOf(minji)) : connectionFailure()),
    })
    renderApp(viewWithoutHome)
    await headline()
    isServerUp = false
    await passSeconds(61)
    expect(await screen.findByText(/최신 결과를 불러오지 못했어요/)).toBeInTheDocument()
    expect(await headline()).toHaveTextContent('23:12')
    isServerUp = true
    await userEvent.click(screen.getByRole('button', { name: /새로고침/ }))
    expect(screen.queryByText(/최신 결과를 불러오지 못했어요/)).not.toBeInTheDocument()
  })

  test('stops and tells that the meeting ended', async () => {
    let isExpired = false
    const requests = stubApi({
      [meetingUrl]: () =>
        isExpired ? problem(410, 'MEETING_EXPIRED') : Response.json(meetingOf(minji)),
    })
    renderApp(viewWithoutHome)
    await headline()
    isExpired = true
    await passSeconds(60)
    expect(await screen.findByRole('heading', { name: '끝난 모임이에요' })).toBeInTheDocument()
    const countWhenEnded = requests.length
    await passSeconds(180)
    expect(requests).toHaveLength(countWhenEnded)
  })
})

test('tells apart a missing meeting and a lost connection', async () => {
  stubApi({ [meetingUrl]: () => problem(404, 'MEETING_NOT_FOUND') })
  renderApp(viewWithoutHome)
  expect(await screen.findByRole('heading', { name: '모임을 찾을 수 없어요' })).toBeInTheDocument()
})

test('offers another try when the first load fails', async () => {
  stubApi({ [meetingUrl]: connectionFailure })
  renderApp(viewWithoutHome)
  expect(await screen.findByRole('button', { name: '다시 시도' })).toBeInTheDocument()
})
