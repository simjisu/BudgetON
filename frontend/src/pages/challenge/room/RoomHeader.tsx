import { useState } from 'react'
import { useNavigate } from 'react-router'
import type { RoomDetail } from '../../../types/room'
import { BTN_SM, CHIP, CHIP_OFF, GHOST } from '../public/styles'
import Tag from '../public/Tag'
import InviteModal from './InviteModal'
import LeaveModal from './LeaveModal'
import { limitButtonText } from './roomText'
import TransferOwnerModal from './TransferOwnerModal'

/** 위쪽 버튼이 여는 팝업: 방장 양도(CHL-112) · 초대 코드·링크(CHL-111) · 나가기 확인(CHL-113) */
type Popup = 'transfer' | 'invite' | 'leave' | null

/** CHL-003·004 위쪽: 뒤로 가기, 방 이름·꼬리표, 방장 양도·초대 코드·한도·나가기 버튼 */
export default function RoomHeader({ room, onChangeLimit }: { room: RoomDetail; onChangeLimit: () => void }) {
  const navigate = useNavigate()
  const { round } = room
  const notStarted = round.phase === 'NOT_STARTED'
  const limitText = notStarted ? null : limitButtonText(room)
  const button = `${BTN_SM} ${GHOST}`
  const [popup, setPopup] = useState<Popup>(null)
  const close = () => setPopup(null)

  return (
    <>
      <div className="flex flex-wrap items-center gap-2.5">
        <button type="button" className={`${CHIP} ${CHIP_OFF}`} onClick={() => navigate('/challenges')}>
          ← 챌린지
        </button>
      </div>
      <div className="flex flex-wrap items-center gap-2.5">
        <h1 className="m-0 text-[28px] leading-[1.25] font-bold tracking-[-0.5px] text-balance">{room.name}</h1>
        <Tag>{room.roomType === 'PUBLIC' ? '공개방' : '초대방'}</Tag>
        {round.recruiting && <Tag tone="ac">모집 중</Tag>}
        {!notStarted && <Tag tone="ok">진행 중 · {round.dayNo}일째</Tag>}
        {room.tags.map((tag) => (
          <Tag key={tag}>#{tag}</Tag>
        ))}
        <div className="ml-auto flex flex-wrap gap-1.5">
          {room.owner && room.members.length > 1 && (
            <button type="button" className={button} onClick={() => setPopup('transfer')}>
              방장 양도
            </button>
          )}
          {room.roomType === 'INVITE' && round.recruiting && (
            <button type="button" className={button} onClick={() => setPopup('invite')}>
              초대 코드·링크
            </button>
          )}
          {limitText && (
            <button type="button" className={button} onClick={onChangeLimit}>
              {limitText}
            </button>
          )}
          <button type="button" className={button} onClick={() => setPopup('leave')}>
            나가기
          </button>
        </div>
      </div>
      {popup === 'transfer' && <TransferOwnerModal room={room} onClose={close} />}
      {popup === 'invite' && <InviteModal roomId={room.roomId} onClose={close} />}
      {popup === 'leave' && <LeaveModal room={room} onClose={close} />}
    </>
  )
}
