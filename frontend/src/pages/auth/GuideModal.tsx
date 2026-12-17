import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { changeAiConsent, changeNotifySettings } from '../../api/settingApi'
import { completeGuide, ME_QUERY_KEY } from '../../api/userApi'
import { useToast } from '../../components/toast/toastContext'
import type { MeResponse } from '../../types/user'

const RETRY = '잠시 문제가 생겼어요. 다시 시도해 주세요.'

const INTRO = [
  ['가계부에 기록해요', "홈 달력에서 날짜별 지출을 보고, '가계부 작성'으로 바로 기록해요."],
  ['친구와 30일 챌린지', '방을 만들거나 공개방에 들어가 각자 한도를 지켜요. 다른 사람에게는 %만 보여요.'],
  ['끝나면 결과와 AI 리포트', '30일이 끝나면 성공·실패와 함께 실제 금액으로 소비 원인과 개선안을 알려 드려요.'],
] as const

const NOTIFY_STEP = INTRO.length
const TOTAL = INTRO.length + 2
const BTN = 'h-[46px] rounded-[23px] px-5 text-[15px] font-bold disabled:opacity-60'
const GHOST = `${BTN} border border-line bg-surface text-fg`
const PRIMARY = `${BTN} border-0 bg-btn text-btn-fg`

/**
 * SYS-008 첫 방문 안내. 가입 직후(내 정보의 guideDone이 false인 동안) 화면 위에 뜬다.
 * [시작하기]에서 USR-06(알림)·USR-07(AI 동의)을 먼저 저장한 뒤 USR-08(안내 완료)을 부른다.
 * 닫기 버튼은 없다(안내를 마쳐야 guideDone이 true가 된다).
 */
export default function GuideModal() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [step, setStep] = useState(0)
  const [notify, setNotify] = useState(true)
  const [agree, setAgree] = useState(false) // 선택 동의라 기본은 해제

  const finish = useMutation({
    mutationFn: async () => {
      await changeNotifySettings({ notifyAll: notify, notifyAiAlert: notify })
      await changeAiConsent(agree)
      await completeGuide()
    },
    onSuccess: () => {
      queryClient.setQueryData<MeResponse>(ME_QUERY_KEY, (me) => (me ? { ...me, guideDone: true } : me))
      void queryClient.invalidateQueries({ queryKey: ME_QUERY_KEY })
      toast('Budget:ON을 시작해요')
    },
    onError: () => toast(RETRY),
  })

  return (
    <div className="fixed inset-0 z-[100] flex items-center justify-center bg-scrim p-4">
      <div role="dialog" aria-modal="true" aria-label="첫 방문 안내" className="flex max-h-[calc(100vh-32px)] w-[min(560px,100%)] flex-col gap-[15px] overflow-auto rounded-[20px] bg-surface p-[26px] text-fg shadow-popup">
        <h3 className="m-0 text-[20px] font-bold tracking-[-0.3px]">Budget:ON에 오신 걸 환영해요</h3>
        <div className="flex gap-1.5" aria-hidden="true">
          {Array.from({ length: TOTAL }, (_, k) => (
            <i key={k} className={`h-1 flex-1 rounded-full ${k <= step ? 'bg-accent' : 'bg-line'}`} />
          ))}
        </div>
        {step < NOTIFY_STEP && (
          <>
            <div className="rounded-[14px] bg-accent-soft px-[22px] py-[30px] text-center">
              <div className="text-[12px] text-muted">안내 {step + 1} / {INTRO.length}</div>
              <div className="my-1.5 text-[19px] font-bold">{INTRO[step][0]}</div>
              <div className="text-[14px] text-muted">{INTRO[step][1]}</div>
            </div>
            <div className="flex items-center justify-between">
              <button type="button" className={GHOST} onClick={() => setStep(NOTIFY_STEP)}>안내 건너뛰기</button>
              <button type="button" className={PRIMARY} onClick={() => setStep(step + 1)}>다음</button>
            </div>
          </>
        )}
        {step === NOTIFY_STEP && (
          <>
            <div className="py-2 text-center">
              <div className="text-[19px] font-bold">알림을 받을까요?</div>
              <div className="mt-2 text-[14px] text-muted">
                소진율 80%·100% 경고, 투표 요청, 챌린지 결과, 방 소식을 알려 드려요. '나중에'를 고르면 모든 알림이 꺼지고, 설정에서 언제든 바꿀 수 있어요.
              </div>
            </div>
            <ul className="m-0 list-none rounded-2xl border border-line px-4 py-1 text-[13px]">
              {['소진율 경고', '투표 요청·결과', '챌린지 결과·AI 리포트', '방 소식 (방장 넘겨받음·방 소멸·다음 기간 한도 확인 등)'].map((item) => (
                <li key={item} className="border-b border-line py-2.5 last:border-b-0">{item}</li>
              ))}
            </ul>
            <div className="flex gap-2.5">
              <button type="button" className={`${GHOST} flex-1`} onClick={() => { setNotify(false); setStep(step + 1) }}>나중에</button>
              <button type="button" className={`${PRIMARY} flex-1`} onClick={() => { setNotify(true); setStep(step + 1) }}>알림 허용</button>
            </div>
          </>
        )}
        {step === TOTAL - 1 && (
          <>
            <div className="py-2 text-center">
              <div className="text-[19px] font-bold">AI 분석을 위한 개인정보 수집 동의</div>
              <div className="mt-2 text-[14px] text-muted">AI 도우미와 AI 리포트는 내 가계부 기록을 분석해요.</div>
            </div>
            <div className="rounded-2xl border border-line px-4 py-3.5 text-[13px] leading-[1.8]">
              <b>수집 항목</b> 가계부 기록(날짜·카테고리·금액 · 소카테고리는 쓰지 않아요), 챌린지 한도·소진율<br />
              <b>이용 목적</b> AI 소비 분석, AI 리포트 생성<br />
              <b>보관 기간</b> 탈퇴 시까지 · 설정에서 동의를 철회할 수 있어요
            </div>
            <label className="flex cursor-pointer items-center gap-2 text-[13px]">
              <input type="checkbox" className="size-5 accent-accent" checked={agree} onChange={(e) => setAgree(e.target.checked)} />
              AI 분석을 위한 개인정보 수집·이용에 동의해요 (선택)
            </label>
            <div className="text-[12px] text-muted">동의하지 않아도 가계부와 챌린지는 쓸 수 있어요. AI 기능만 제한돼요.</div>
            <button type="button" disabled={finish.isPending} className={`${PRIMARY} h-[46px]`} onClick={() => finish.mutate()}>시작하기</button>
          </>
        )}
      </div>
    </div>
  )
}
