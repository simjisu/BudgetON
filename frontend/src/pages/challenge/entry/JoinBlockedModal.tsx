import { BTN, PRIMARY } from '../public/styles'
import Modal from './Modal'

/** CHL-106 참여할 수 없는 초대 링크. [확인]을 누르면 챌린지 홈(CHL-001)으로 간다. */
export default function JoinBlockedModal({ text, onClose }: { text: string; onClose: () => void }) {
  return (
    <Modal title="참여할 수 없는 초대 링크예요" onClose={onClose}>
      <div className="text-[14px]">{text}</div>
      <button type="button" className={`${BTN} ${PRIMARY}`} onClick={onClose}>
        확인
      </button>
    </Modal>
  )
}
