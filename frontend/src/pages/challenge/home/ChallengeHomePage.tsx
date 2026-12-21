import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { getMyRooms, myRoomsQueryKey } from '../../../api/roomApi'
import { searchPublicRooms } from '../../../api/publicRoomApi'
import { useMe } from '../../../api/userApi'
import type { PublicRoom } from '../../../types/publicRoom'
import type { ChallengeRecord, RecordStatus } from '../../../types/record'
import type { LoginState } from '../../auth/loginState'
import RoomCards from '../../home/RoomCards'
import { useGoLogin } from '../../settings/settingsShared'
import ErrorPage from '../../status/ErrorPage'
import { md } from '../entry/entryText'
import RoomEntryFlow from '../entry/RoomEntryFlow'
import type { EntryStart } from '../entry/RoomEntryFlow'
import { StatusTags } from '../public/PublicRoomsPage'
import { toMan } from '../public/searchQuery'
import { BTN, CARD, CHIP, CHIP_OFF, GHOST, GUEST, PRIMARY } from '../public/styles'
import Tag from '../public/Tag'

/** 참여할 수 있는 방 수(HOM-01 maxRooms와 같음) */
const MAX_ROOMS = 3

/** 지난 챌린지 결과 표시: 왼쪽 아이콘 글자, 꼬리표 글자, 꼬리표 색 */
const FINISHED_TEXT: Partial<Record<RecordStatus, { icon: string; label: string; tone: 'plain' | 'ok' | 'bad' }>> = {
  SUCCESS: { icon: '성공', label: '성공', tone: 'ok' },
  FAIL: { icon: '실패', label: '실패', tone: 'bad' },
  ABANDONED: { icon: '포기', label: '중도 포기', tone: 'plain' },
  DISSOLVED: { icon: '소멸', label: '방 소멸', tone: 'plain' },
}

const ROW = 'flex min-h-[62px] items-center gap-3 border-t border-line py-3 first:border-t-0'
const ICON =
  'inline-flex h-[34px] w-[34px] flex-none items-center justify-center rounded-[10px] bg-sunk text-[11px] font-bold text-muted'
const LINK = 'ml-auto border-0 bg-transparent p-0 text-[12px] font-medium text-accent'

/** 로그인하면 챌린지 홈으로 돌아온다 */
const LOGIN_STATE: LoginState = { from: '/challenges' }

/** 기록 화면(HIS-001)이 '← 챌린지' 버튼을 보이도록 챌린지 홈에서 왔다고 알린다 */
const FROM_CHALLENGE = { from: 'challenge' }

/** CHL-001 챌린지 홈: 참여 중인 방, 진행 중인 공개방 4개, 지난 챌린지 4개. 로그인 전(SYS-009)은 공개방만 보여 준다 */
export default function ChallengeHomePage() {
  const navigate = useNavigate()
  const [entry, setEntry] = useState<EntryStart | null>(null)
  const me = useMe()
  // 로그인 여부를 확인하는 동안(undefined)은 로그인 전으로 보지 않는다
  const guest = me.data === null
  // 로그인 전이면 방을 만들거나 참여하지 않고, 로그인 안내와 함께 로그인 화면으로(로그인 뒤 챌린지 홈으로 돌아온다)
  const goLogin = useGoLogin()
  const start = (next: EntryStart) => (guest ? goLogin('/challenges') : setEntry(next))
  const { data } = useQuery({
    queryKey: myRoomsQueryKey,
    queryFn: getMyRooms,
    throwOnError: true,
    enabled: !!me.data,
  })
  const joinedCount = data?.joined.length ?? 0

  if (me.isError) return <ErrorPage onRetry={() => void me.refetch()} />

  return (
    <>
      <div className="flex flex-wrap items-end gap-2.5">
        <div>
          <h1 className="m-0 text-[28px] leading-[1.25] font-bold tracking-[-0.5px] text-balance">챌린지</h1>
          <div className="mt-1 text-[15px] text-muted">
            {guest
              ? '공개방은 둘러볼 수 있어요 · 참여는 로그인 후 가능해요'
              : `참여 중 ${joinedCount}/${MAX_ROOMS} · 친구와 30일 동안 함께 한도를 지켜요`}
          </div>
        </div>
        <div className="ml-auto flex flex-wrap gap-1.5">
          <button
            type="button"
            disabled={me.data === undefined}
            className={`${BTN} ${PRIMARY} ${guest ? GUEST : ''}`}
            onClick={() => start({ kind: 'create' })}
          >
            + 방 만들기
          </button>
          <button
            type="button"
            disabled={me.data === undefined}
            className={`${BTN} ${GHOST} ${guest ? GUEST : ''}`}
            onClick={() => start({ kind: 'code' })}
          >
            초대 코드로 참여
          </button>
        </div>
      </div>
      {guest && (
        <div className={CARD}>
          <div className="flex flex-col items-center gap-4 px-2.5 py-[26px] text-center text-muted">
            로그인하면 참여 중인 챌린지가 여기에 보여요
            <div className="flex gap-2">
              <button
                type="button"
                className={`${BTN} ${PRIMARY}`}
                onClick={() => navigate('/login', { state: LOGIN_STATE })}
              >
                로그인
              </button>
              <button type="button" className={`${BTN} ${GHOST}`} onClick={() => navigate('/signup')}>
                회원가입
              </button>
            </div>
          </div>
        </div>
      )}
      {data &&
        (data.joined.length ? (
          <RoomCards home={{ rooms: data.joined, joinedCount, maxRooms: MAX_ROOMS }} />
        ) : (
          <div className={`${CARD} flex items-center justify-center text-center text-muted`}>
            참여 중인 챌린지가 없어요. 방을 만들거나 공개방에 참여해 보세요.
          </div>
        ))}
      {!guest && <div className="text-[12px] text-muted">참여 중인 방이 3개면 새 방을 만들거나 참여할 수 없어요.</div>}
      <div className="flex flex-wrap items-stretch gap-[18px]">
        <PublicRoomsCard />
        {guest && <FinishedCard records={[]} guest />}
        {data && <FinishedCard records={data.finished} />}
      </div>
      {entry && <RoomEntryFlow start={entry} onClose={() => setEntry(null)} />}
    </>
  )
}

/** 진행 중인 공개방: 지금 참여할 수 있는 방 4개(PUB-01 size=4) */
function PublicRoomsCard() {
  const navigate = useNavigate()
  const { data } = useQuery({
    queryKey: ['publicRooms', { onlyJoinable: true, size: 4 }],
    queryFn: () => searchPublicRooms({ onlyJoinable: true, size: 4 }),
    throwOnError: true,
  })
  return (
    <div className={`${CARD} min-w-0 flex-[1_1_380px]`}>
      <div className="mb-2 flex flex-wrap items-center gap-2.5">
        <h2 className="m-0 text-[17px] font-bold tracking-[-0.2px]">진행 중인 공개방</h2>
        <span className="text-[12px] text-muted">지금 참여할 수 있는 방</span>
        <button type="button" className={LINK} onClick={() => navigate('/public-rooms')}>
          전체 보기 →
        </button>
      </div>
      {data?.items.map((room) => <PublicRoomRow key={room.roomId} room={room} />)}
    </div>
  )
}

function PublicRoomRow({ room }: { room: PublicRoom }) {
  const condition =
    room.limitMethod === 'RATIO'
      ? `수입 ${(room.incomeMin ?? 0) / 10_000}~${toMan(room.incomeMax ?? 0)}`
      : `고정한도 ${toMan(room.fixedLimit ?? 0)}원`
  return (
    <div className={ROW}>
      <span className={ICON}>공개</span>
      <div className="min-w-0 flex-1">
        <b>{room.name}</b>
        <div className="text-[12px] text-muted">
          {room.tags.map((tag) => `#${tag}`).join(' ')} · {condition}
        </div>
      </div>
      <span className="text-[12px] text-muted tabular-nums">
        {room.memberCount}/{room.capacity}명
      </span>
      <StatusTags room={room} />
    </div>
  )
}

/** 지난 챌린지 최근 4개. 나간 방·중도 포기는 연하게, 결과 페이지는 성공·실패만 */
function FinishedCard({ records, guest = false }: { records: ChallengeRecord[]; guest?: boolean }) {
  const navigate = useNavigate()
  return (
    <div className={`${CARD} min-w-0 flex-[1_1_380px]`}>
      <div className="mb-2 flex flex-wrap items-center gap-2.5">
        <h2 className="m-0 text-[17px] font-bold tracking-[-0.2px]">지난 챌린지</h2>
        <button
          type="button"
          className={LINK}
          onClick={() => navigate('/records?tab=challenge', { state: FROM_CHALLENGE })}
        >
          전체 보기 →
        </button>
      </div>
      {records.length ? (
        records.map((record) => {
          const text = FINISHED_TEXT[record.status]
          if (!text) return null
          const judged = record.status === 'SUCCESS' || record.status === 'FAIL'
          const faded = record.left || record.status === 'ABANDONED'
          return (
            <div key={record.recordId} className={`${ROW} ${faded ? 'text-muted opacity-50' : ''}`}>
              <span className={ICON}>{text.icon}</span>
              <div className="min-w-0 flex-1">
                <b>{record.roomName}</b> {record.left && <Tag>나간 방</Tag>}
                <div className="text-[12px] text-muted tabular-nums">
                  {record.roundNo}번째 기간 · {md(record.startDate)} ~ {md(record.endDate)}
                </div>
              </div>
              <Tag tone={text.tone}>{text.label}</Tag>
              {judged && (
                <button
                  type="button"
                  className={`${CHIP} ${CHIP_OFF} h-7`}
                  onClick={() => navigate(`/results/${record.recordId}`)}
                >
                  결과 보기
                </button>
              )}
            </div>
          )
        })
      ) : (
        <div className="py-[18px] text-center text-[13px] text-muted">
          {guest ? '로그인하면 지난 챌린지 기록이 보여요' : '아직 끝난 챌린지가 없어요'}
        </div>
      )}
    </div>
  )
}
