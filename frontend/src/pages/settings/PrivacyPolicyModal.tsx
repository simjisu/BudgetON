import policyMarkdown from '../../../../docs/spec/개인정보처리방침.md?raw'
import LegalModal from './LegalModal'
import { parseLegalMarkdown } from './legalMarkdown'

// 본문은 docs/spec/개인정보처리방침.md를 그대로 읽는다. 문구를 고치려면 그 문서를 고친다.
const policy = parseLegalMarkdown(policyMarkdown)

/** SET-103 개인정보 처리방침 */
export default function PrivacyPolicyModal({ onClose }: { onClose: () => void }) {
  return <LegalModal title="개인정보 처리방침" document={policy} onClose={onClose} />
}
