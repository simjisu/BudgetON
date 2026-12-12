import { BTN, PRIMARY } from '../public/styles'
import { BLOCK_TEXT } from './entryText'
import Modal from './Modal'

/** CHL-114 참여 개수 초과 안내. 이미 3개에 참여 중일 때 방 만들기·초대 코드로 참여를 막는다. */
export default function RoomLimitModal({ onClose }: { onClose: () => void }) {
  return (
    <Modal title="참여 개수 초과" onClose={onClose}>
      <div className="text-[14px]">{BLOCK_TEXT.MAX_ROOMS}</div>
      <div className="flex">
        <button type="button" className={`${BTN} ${PRIMARY} ml-auto`} onClick={onClose}>
          확인
        </button>
      </div>
    </Modal>
  )
}
