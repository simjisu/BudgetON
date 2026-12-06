import SettingsModal from './SettingsModal'
import type { LegalDocument } from './legalMarkdown'

type LegalModalProps = {
  title: string
  document: LegalDocument
  onClose: () => void
}

/** SET-103·104가 함께 쓰는 전문 보기 팝업: 안내 한 줄 → 스크롤 상자 → [확인] */
export default function LegalModal({ title, document, onClose }: LegalModalProps) {
  return (
    <SettingsModal title={title} onClose={onClose}>
      <div className="text-[12px] text-[#6E6D76]">{document.title} · 아래로 스크롤해서 전체 내용을 볼 수 있어요</div>
      <div className="max-h-[min(560px,calc(100vh-190px))] overflow-auto rounded-xl border border-[#ECEBEE] px-[18px] py-4 text-[13px] leading-[1.75] text-[#1F1F23]">
        {document.blocks.map((block, i) => {
          switch (block.kind) {
            case 'heading':
              return (
                <b key={i} className="mt-4 mb-[6px] block text-[14px] text-[#1F1F23]">
                  {block.text}
                </b>
              )
            case 'list':
              return (
                <ul key={i} className="mt-1 mb-[10px] list-disc pl-5">
                  {block.items.map((item, j) => (
                    <li key={j}>{item}</li>
                  ))}
                </ul>
              )
            case 'effectiveDate':
              return (
                <p key={i} className="mt-4 mb-0 text-[#6E6D76]">
                  {block.text}
                </p>
              )
            default:
              return (
                <p key={i} className="m-0 mb-2">
                  {block.text}
                </p>
              )
          }
        })}
      </div>
      <button
        type="button"
        autoFocus
        onClick={onClose}
        className="inline-flex h-[42px] items-center justify-center rounded-[21px] border border-[#8F5E72] bg-[#8F5E72] px-5 font-medium text-white"
      >
        확인
      </button>
    </SettingsModal>
  )
}
