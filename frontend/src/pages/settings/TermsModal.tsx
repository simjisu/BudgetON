import termsMarkdown from '../../../../docs/spec/이용약관.md?raw'
import LegalModal from './LegalModal'
import { parseLegalMarkdown } from './legalMarkdown'

// 본문은 docs/spec/이용약관.md를 그대로 읽는다. 문구를 고치려면 그 문서를 고친다.
const terms = parseLegalMarkdown(termsMarkdown)

/** SET-104 이용약관 */
export default function TermsModal({ onClose }: { onClose: () => void }) {
  return <LegalModal title="이용약관" document={terms} onClose={onClose} />
}
