/** 임시 화면. 담당자가 화면을 만들면 routes.tsx에서 바꾸고, 쓰는 곳이 없어지면 이 파일을 지운다. */
export default function PlaceholderPage({ screenId, title }: { screenId: string; title: string }) {
  return (
    <section className="rounded-[18px] border border-line bg-surface p-6 shadow-card">
      <h1 className="m-0 text-[24px] font-bold">{title}</h1>
      <p className="m-0 mt-1 text-[13px] text-muted">{screenId} · 준비 중</p>
    </section>
  )
}
