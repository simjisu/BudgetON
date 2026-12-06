import SettingsModal from './SettingsModal'

const FAQ = [
  {
    question: '한도는 언제 바꿀 수 있나요?',
    answer:
      '시작 전(모집 중)에는 언제든 바꿀 수 있어요. 새 기간이 시작되면 72시간 안에는 투표 없이 기준 수입·비율·한도를 바꿀 수 있어요. 그 뒤에는 한도가 잠겨서 낮추기는 바로 적용되고, 올리기는 투표로 전원 찬성이 필요해요. 고정한도 방은 모두 같은 한도라 바꿀 수 없어요(카테고리 한도만 시작 후 72시간 안에 바꿀 수 있어요).',
  },
  {
    question: '다른 사람이 내 지출 금액을 볼 수 있나요?',
    answer: '아니요. 소진율과 비율만 보여요.',
  },
  {
    question: 'AI 도우미는 하루 몇 번 쓸 수 있나요?',
    answer: '하루 3회, 한 달 30회예요.',
  },
]

/** SET-105 고객 센터 */
export default function HelpCenterModal({ onClose }: { onClose: () => void }) {
  return (
    <SettingsModal title="고객 센터" onClose={onClose}>
      <div>
        {FAQ.map(({ question, answer }) => (
          <div key={question} className="flex items-center gap-3 border-t border-[#ECEBEE] py-3 first:border-t-0">
            <div>
              <b className="text-[12px]">{question}</b>
              <div className="text-[12px] text-[#6E6D76]">{answer}</div>
            </div>
          </div>
        ))}
      </div>
      <div className="text-[12px] text-[#6E6D76]">문의 메일 (예시): privacy@budgeton.example</div>
    </SettingsModal>
  )
}
