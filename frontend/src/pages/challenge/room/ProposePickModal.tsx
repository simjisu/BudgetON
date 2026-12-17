import { useQuery } from '@tanstack/react-query'
import { getVoteBox } from '../../../api/voteApi'
import type { RoomDetail } from '../../../types/room'
import Modal from '../entry/Modal'

export type ProposeKind = 'limit' | 'rule'

type Props = { room: RoomDetail; onPick: (kind: ProposeKind) => void; onClose: () => void }

/**
 * CHL-108 투표 올리기 선택. 진행 중인 투표가 없을 때 투표함 카드에서 연다.
 * '내 한도 변경'은 수입 비율형 방에서 시작 후 72시간이 지난 뒤에만 보인다(VOT-01 canProposeLimitUp).
 * 29일째부터 막히는 것은 고른 뒤 팝업(CHL-109·110)의 버튼 위에서 알린다.
 */
export default function ProposePickModal({ room, onPick, onClose }: Props) {
  const { data: box } = useQuery({ queryKey: ['votes', room.roomId], queryFn: () => getVoteBox(room.roomId) })
  return (
    <Modal title="무엇을 투표에 올릴까요?" onClose={onClose}>
      <div className="text-muted">
        진행 중인 투표가 없어요. 한 방에 투표는 하나씩 진행돼요.
        {room.round.freeChange && (
          <>
            <br />
            지금은 시작 후 72시간 안이라 내 한도는 투표 없이 바꿀 수 있어요 (방 위 '내 한도 다시 설정')
          </>
        )}
      </div>
      {box?.canProposeLimitUp && (
        <Option icon="₩" title="내 한도 변경" sub="낮추기는 바로 적용 · 올리기는 전원 찬성 투표" onClick={() => onPick('limit')} />
      )}
      <Option icon="✎" title="방 규칙 변경" sub="규칙을 바꾸거나 새 규칙을 추가해요 · 전원 찬성 투표" onClick={() => onPick('rule')} />
    </Modal>
  )
}

function Option({ icon, title, sub, onClick }: { icon: string; title: string; sub: string; onClick: () => void }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="flex items-center gap-3.5 rounded-[14px] border border-line bg-surface p-4 text-left"
    >
      <span className="flex h-11 w-11 flex-none items-center justify-center rounded-xl bg-accent-soft text-[20px] font-bold text-accent">
        {icon}
      </span>
      <span>
        <b className="text-[15px]">{title}</b>
        <div className="text-[12px] text-muted">{sub}</div>
      </span>
      <span className="ml-auto text-muted">›</span>
    </button>
  )
}
