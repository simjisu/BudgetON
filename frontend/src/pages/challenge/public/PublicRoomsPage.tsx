import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useLocation, useNavigate, useSearchParams } from 'react-router'
import { searchPublicRooms } from '../../../api/publicRoomApi'
import { useMe } from '../../../api/userApi'
import type { PublicRoom } from '../../../types/publicRoom'
import { useGoLogin } from '../../settings/settingsShared'
import RoomEntryFlow from '../entry/RoomEntryFlow'
import type { EntryStart } from '../entry/RoomEntryFlow'
import IncomeRangeSlider from './IncomeRangeSlider'
import MethodPicker from './MethodPicker'
import Tag from './Tag'
import { EMPTY_SEARCH, INCOME_TOP, fromSearchParams, incomeText, parseQuery, publicRoomsPath, toApiParams, toMan } from './searchQuery'
import type { PublicSearch } from './searchQuery'
import { BTN, BTN_SM, CARD, CHIP, CHIP_OFF, GHOST, GUEST, INPUT, METHOD_LABEL, PRIMARY } from './styles'

/** CHL-002 챌린지 홈 · 공개방. 검색 조건은 주소(?q=…)에서 읽는다. 로그인 전(SYS-009)은 둘러보기만, 만들기·참여는 흐리게 두고 누르면 로그인 안내 */
export default function PublicRoomsPage() {
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const search = fromSearchParams(params)
  const [entry, setEntry] = useState<EntryStart | null>(null)
  const me = useMe()
  const signedIn = !!me.data
  // 로그인 확인 중이면 버튼을 막고, 로그인 전이면 방을 만들거나 참여하지 않고 로그인 안내와 함께 로그인 화면으로
  // (로그인 뒤 지금 검색 조건 그대로 이 화면으로 돌아온다. 챌린지 홈과 같음)
  const checking = me.data === undefined
  const guest = me.data === null
  const location = useLocation()
  const goLogin = useGoLogin()
  const start = (next: EntryStart) => (guest ? goLogin(location.pathname + location.search) : setEntry(next))
  const { data } = useQuery({
    queryKey: ['publicRooms', toApiParams(search)],
    queryFn: () => searchPublicRooms(toApiParams(search)),
    throwOnError: true,
  })

  return (
    <>
      <div className="flex flex-wrap items-center gap-2.5">
        <button type="button" className={`${CHIP} ${CHIP_OFF}`} onClick={() => navigate('/challenges')}>
          ← 챌린지
        </button>
      </div>
      <div className="flex flex-wrap items-end gap-2.5">
        <div>
          <h1 className="m-0 text-[28px] leading-[1.25] font-bold tracking-[-0.5px] text-balance">공개방</h1>
          <div className="mt-1 text-[15px] text-muted">지금 만들어진 공개방 전체 · 수입이 비슷한 사람끼리 모일 수 있어요</div>
        </div>
        <div className="ml-auto flex flex-wrap gap-1.5">
          <button
            type="button"
            className={`${BTN} ${PRIMARY} ${guest ? GUEST : ''}`}
            disabled={checking}
            onClick={() => start({ kind: 'create', draft: { roomType: 'PUBLIC' } })}
          >
            + 공개방 만들기
          </button>
        </div>
      </div>
      {/* 주소가 바뀌면(상단 검색창에서 검색) 입력 칸을 새 조건으로 다시 채운다. */}
      <SearchForm key={params.toString()} initial={search} onApply={(next) => navigate(publicRoomsPath(next))} />
      {data && (
        <div className={CARD}>
          <h2 className="m-0 mb-2 text-[17px] font-bold tracking-[-0.2px]">공개방 {data.totalCount}개</h2>
          {data.items.length ? (
            data.items.map((room) => (
              <RoomRow
                key={room.roomId}
                room={room}
                canJoin={signedIn && room.joinable}
                guest={guest}
                onJoin={() => start({ kind: 'publicRoom', roomId: room.roomId })}
              />
            ))
          ) : (
            <div className="flex flex-col items-center justify-center gap-1.5 px-2.5 py-[26px] text-center text-muted">
              조건에 맞는 공개방이 없어요
            </div>
          )}
        </div>
      )}
      {data && data.items.length === 0 && (
        <div className="flex flex-wrap items-center gap-2.5 rounded-[18px] bg-accent-soft p-[22px]">
          <span className="text-[13px] text-muted">원하는 방이 없나요?</span>
          <button
            type="button"
            className={`${BTN_SM} ${PRIMARY} ${guest ? GUEST : ''}`}
            disabled={checking}
            onClick={() => start({ kind: 'create', draft: draftFromSearch(search) })}
          >
            이 조건으로 방 만들기
          </button>
        </div>
      )}
      {entry && <RoomEntryFlow start={entry} onClose={() => setEntry(null)} />}
    </>
  )
}

/** '이 조건으로 방 만들기': 검색한 태그·참여 수입 범위·한도 방식으로 공개방 만들기를 채운다. */
function draftFromSearch(search: PublicSearch) {
  const ranged = search.incomeMin > 0 || search.incomeMax < INCOME_TOP
  return {
    roomType: 'PUBLIC' as const,
    tags: parseQuery(search.q).tags.filter((tag) => tag.length <= 10).slice(0, 5),
    limitMethod: search.limitMethod ?? 'RATIO',
    ...(ranged ? { incomeMin: search.incomeMin, incomeMax: search.incomeMax } : {}),
    fromSearch: true,
  }
}

function SearchForm({ initial, onApply }: { initial: PublicSearch; onApply: (search: PublicSearch) => void }) {
  const [form, setForm] = useState(initial)
  const income = parseQuery(form.q).income

  return (
    <form
      className={`${CARD} flex flex-col gap-3.5`}
      onSubmit={(e) => {
        e.preventDefault()
        onApply(form)
      }}
    >
      <div className="flex flex-wrap items-center gap-2.5">
        <h2 className="m-0 text-[17px] font-bold tracking-[-0.2px]">검색 조건</h2>
        <span className="text-[12px] text-muted">여기서 바로 바꿀 수 있어요</span>
      </div>
      <div className="flex flex-wrap items-center gap-2.5">
        <label className="w-14 text-[12px] text-muted" htmlFor="pubQ">
          검색어
        </label>
        <input
          id="pubQ"
          className={`${INPUT} max-w-[360px] flex-[1_1_220px]`}
          value={form.q}
          placeholder="예: 대학생 100만원"
          onChange={(e) => setForm({ ...form, q: e.target.value })}
        />
        {income !== null && (
          <span className="text-[12px] text-accent">수입 {incomeText(income)}인 사람이 참여할 수 있는 방을 찾아요</span>
        )}
      </div>
      <div className="flex flex-wrap items-end gap-[26px]">
        <div className="flex-[1_1_320px]">
          <IncomeRangeSlider
            label="방이 정한 참여 수입 범위"
            min={form.incomeMin}
            max={form.incomeMax}
            onChange={(incomeMin, incomeMax) => setForm({ ...form, incomeMin, incomeMax })}
          />
        </div>
        <div>
          <span className="mb-1.5 block text-[12px] text-muted">한도 방식</span>
          <MethodPicker variant="seg" value={form.limitMethod} onChange={(limitMethod) => setForm({ ...form, limitMethod })} />
        </div>
      </div>
      <div className="flex flex-wrap items-center gap-2.5">
        <button type="submit" className={`${BTN_SM} ${PRIMARY}`}>
          조건 적용
        </button>
        <button type="button" className={`${BTN_SM} ${GHOST}`} onClick={() => onApply(EMPTY_SEARCH)}>
          조건 취소 (전체 공개방 보기)
        </button>
        <label className="ml-auto flex items-center gap-1.5 text-[12px]">
          <input
            type="checkbox"
            checked={form.onlyJoinable}
            onChange={(e) => setForm({ ...form, onlyJoinable: e.target.checked })}
          />
          참여 가능한 방만 보기
        </label>
      </div>
    </form>
  )
}

/** 로그인 전이면 [참여하기]를 흐리게 두고 누르면 로그인 안내(onJoin이 처리) */
function RoomRow({ room, canJoin, guest, onJoin }: { room: PublicRoom; canJoin: boolean; guest: boolean; onJoin: () => void }) {
  const joined = room.blockReason === 'ALREADY_MEMBER'
  return (
    <div className="flex flex-wrap items-center gap-3 border-t border-line py-3 first:border-t-0">
      <span className="inline-flex h-[34px] w-[34px] flex-none items-center justify-center rounded-[10px] bg-sunk text-[11px] font-bold text-muted">
        공개
      </span>
      <div className="min-w-[170px] flex-1">
        <b>{room.name}</b> <Tag>{METHOD_LABEL[room.limitMethod]}</Tag>
        <div className="text-[12px] text-muted">{room.tags.map((tag) => `#${tag}`).join(' ')}</div>
      </div>
      <span className="w-[170px] text-[12px] text-muted tabular-nums">
        {room.limitMethod === 'RATIO'
          ? `수입 ${(room.incomeMin ?? 0) / 10_000}~${toMan(room.incomeMax ?? 0)}`
          : `모두 ${(room.fixedLimit ?? 0).toLocaleString('ko-KR')}원`}
      </span>
      <span className="text-[13px] text-muted tabular-nums">
        {room.memberCount}/{room.capacity}명
      </span>
      <StatusTags room={room} />
      <button
        type="button"
        disabled={!canJoin && !guest}
        className={`${BTN_SM} ${canJoin || guest ? PRIMARY : GHOST} ${guest ? GUEST : ''}`}
        onClick={onJoin}
      >
        {joined ? '참여 중' : '참여하기'}
      </button>
    </div>
  )
}

/** 방 상태: 정원 마감 / 모집 중 · D-n / (모집 중) 진행 중 · n일째 / 판정 대기. 챌린지 홈(CHL-001)도 쓴다 */
export function StatusTags({ room }: { room: PublicRoom }) {
  if (room.memberCount >= room.capacity) return <Tag tone="bad">정원 마감</Tag>
  switch (room.phase) {
    case 'NOT_STARTED':
      return <Tag tone="ac">모집 중 · D-{room.daysUntilStart}</Tag>
    case 'IN_PROGRESS':
      return (
        <>
          {room.recruiting && <Tag tone="ac">모집 중</Tag>}
          <Tag tone="ok">진행 중 · {room.dayNo}일째</Tag>
        </>
      )
    case 'AWAITING_JUDGEMENT':
      return <Tag tone="warn">판정 대기</Tag>
    case 'JUDGED':
      return <Tag>판정 완료</Tag>
  }
}
