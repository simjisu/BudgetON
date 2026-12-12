import type { MeResponse } from '../../types/user'
import { BTN, GHOST } from '../home/styles'
import SettingsModal from './SettingsModal'

/** 한 사람이 동시에 참여할 수 있는 챌린지 수(기능명세서) */
const MAX_ROOMS = 3

/** 가입 시각 → 2026.12.12 (한국 날짜) */
function joinedDate(joinedAt: string) {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Seoul' }).format(new Date(joinedAt)).replace(/-/g, '.')
}

/** SET-101 개인 정보 보기 */
export default function ProfileInfoModal({ me, onClose }: { me: MeResponse; onClose: () => void }) {
  const rows: [string, string][] = [
    ['닉네임', me.nickname ?? '-'],
    ['아이디(이메일)', me.email],
    ['가입일', joinedDate(me.joinedAt)],
    ['참여 중인 챌린지', `${me.activeRoomCount}개 / 최대 ${MAX_ROOMS}개`],
    ['성공한 챌린지', `${me.successCount}회`],
  ]
  return (
    <SettingsModal title="개인 정보" onClose={onClose}>
      <div>
        {rows.map(([label, value], i) => (
          <div key={label} className="flex items-center gap-3 border-t border-line py-3 first:border-t-0">
            <span className="w-[130px] flex-none text-[13px] text-muted">{label}</span>
            {i === 0 ? <b>{value}</b> : <span className={i === 2 ? 'tabular-nums' : undefined}>{value}</span>}
          </div>
        ))}
      </div>
      <button type="button" className={`${BTN} ${GHOST}`} onClick={onClose}>
        닫기
      </button>
    </SettingsModal>
  )
}
