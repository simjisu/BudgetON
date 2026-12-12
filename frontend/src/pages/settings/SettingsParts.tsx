// SET-001·002가 함께 쓰는 화면 부품

/** 프로필 사진(레퍼런스 .avatar). 사진이 없으면 기본 사람 아이콘 */
export function Avatar({ url, size, iconSize }: { url: string | null; size: number; iconSize: number }) {
  return (
    <span
      className="inline-flex flex-none items-center justify-center overflow-hidden rounded-full bg-sunk text-muted"
      style={{ width: size, height: size }}
    >
      {url ? (
        <img src={url} alt="프로필 사진" className="h-full w-full object-cover" />
      ) : (
        <svg width={iconSize} height={iconSize} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
          <circle cx="12" cy="9" r="4" />
          <path d="M4 21c1.5-4 4.5-6 8-6s6.5 2 8 6" />
        </svg>
      )}
    </span>
  )
}

/** 화면 제목(레퍼런스 pageHead) */
export function PageHead({ title, lead }: { title: string; lead?: string }) {
  return (
    <div>
      <h1 className="m-0 text-[28px] leading-[1.25] font-bold tracking-[-0.5px] text-balance">{title}</h1>
      {lead && <div className="mt-1 text-[15px] text-muted">{lead}</div>}
    </div>
  )
}
