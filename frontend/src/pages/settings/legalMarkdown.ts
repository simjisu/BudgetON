// SET-103·104 본문: docs/spec의 처리방침·약관 md를 화면에 그릴 덩어리로 나눈다.
// md에서 쓰는 모양만 다룬다: '# 제목'·'> 메모'(화면에 안 보임), '**굵은 줄**'(문서 제목·조 제목), '- 목록', 그 밖은 문단.

export type LegalBlock =
  | { kind: 'heading'; text: string }
  | { kind: 'paragraph'; text: string }
  | { kind: 'list'; items: string[] }
  | { kind: 'effectiveDate'; text: string }

export type LegalDocument = {
  /** 첫 굵은 줄. 예: 'Budget:ON 개인정보 처리방침' — 화면에서는 본문 상자 위 안내 줄에 쓴다 */
  title: string
  blocks: LegalBlock[]
}

/** md 이스케이프(예: \[설정\])를 풀어 보이는 글자로 만든다 */
const unescape = (text: string) => text.replace(/\\([\\[\]*_])/g, '$1')

export function parseLegalMarkdown(markdown: string): LegalDocument {
  let title = ''
  const blocks: LegalBlock[] = []

  for (const raw of markdown.split(/\r?\n/)) {
    const line = raw.trim()
    if (!line || line.startsWith('#') || line.startsWith('>')) continue

    const bold = line.match(/^\*\*(.+)\*\*$/)
    if (bold) {
      if (!title) title = unescape(bold[1])
      else blocks.push({ kind: 'heading', text: unescape(bold[1]) })
      continue
    }

    if (line.startsWith('- ')) {
      // md에서는 목록 항목 사이에 빈 줄이 있어도 한 목록으로 본다
      const item = unescape(line.slice(2))
      const last = blocks[blocks.length - 1]
      if (last?.kind === 'list') last.items.push(item)
      else blocks.push({ kind: 'list', items: [item] })
      continue
    }

    const text = unescape(line)
    blocks.push(text.startsWith('시행일') ? { kind: 'effectiveDate', text } : { kind: 'paragraph', text })
  }

  return { title, blocks }
}
