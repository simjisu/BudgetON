import Modal from './Modal'

type Props = {
  joinedCount: number
  maxRooms: number
  onCreate: () => void
  onBrowse: () => void
  onCode: () => void
  onClose: () => void
}

/** CHL-101 챌린지 추가: 방 만들기(CHL-102) · 공개방 둘러보기(CHL-002) · 초대 코드로 참여(CHL-104) */
export default function ChallengeAddModal({ joinedCount, maxRooms, onCreate, onBrowse, onCode, onClose }: Props) {
  const options = [
    { icon: '＋', title: '방 만들기', sub: '친구와 새 방을 만들어요 · 공개방 / 초대방', onClick: onCreate },
    { icon: '🔍', title: '공개방 둘러보기', sub: '검색해서 비슷한 사람들의 방에 참여해요', onClick: onBrowse },
    { icon: '🔑', title: '초대 코드로 참여', sub: '친구에게 받은 6자리 코드나 링크로 참여해요', onClick: onCode },
  ]
  return (
    <Modal title="챌린지 추가" onClose={onClose}>
      <div className="text-[13px] text-muted">
        어떤 방법으로 챌린지를 시작할까요? (현재 {joinedCount}/{maxRooms})
      </div>
      {options.map((option) => (
        <button
          key={option.title}
          type="button"
          onClick={option.onClick}
          className="flex items-center gap-3.5 rounded-[14px] border border-line bg-surface p-4 text-left"
        >
          <span className="flex h-11 w-11 flex-none items-center justify-center rounded-xl bg-accent-soft text-[20px] text-accent">
            {option.icon}
          </span>
          <span>
            <b className="text-[15px]">{option.title}</b>
            <div className="text-[12px] text-muted">{option.sub}</div>
          </span>
          <span className="ml-auto text-[13px] text-muted">›</span>
        </button>
      ))}
    </Modal>
  )
}
