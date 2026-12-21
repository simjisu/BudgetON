import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import type { ReactNode } from 'react'
import { useNavigate } from 'react-router'
import { useChangeAiConsent, useChangeNotifySettings } from '../../api/settingApi'
import { useMe } from '../../api/userApi'
import { checkWithdrawal } from '../../api/withdrawalApi'
import { useToast } from '../../components/toast/toastContext'
import type { LoginState } from '../auth/loginState'
import PasswordChangeModal from '../auth/PasswordChangeModal'
import ErrorPage from '../status/ErrorPage'
import { BTN, GHOST, PRIMARY, SKELETON } from '../home/styles'
import AppInfoModal from './AppInfoModal'
import HelpCenterModal from './HelpCenterModal'
import PrivacyPolicyModal from './PrivacyPolicyModal'
import ProfileInfoModal from './ProfileInfoModal'
import { Avatar, PageHead } from './SettingsParts'
import { isExpired, RETRY, useGoLogin } from './settingsShared'
import TermsModal from './TermsModal'
import WithdrawModal, { WithdrawBlockedModal } from './WithdrawModal'

type Popup = 'info' | 'password' | 'policy' | 'terms' | 'help' | 'version' | 'withdraw' | 'withdrawBlocked' | null

/** 로그인하면 설정으로 돌아온다 */
const LOGIN_STATE: LoginState = { from: '/settings' }

/** 저장하는 동안 화면에 먼저 보여 줄 스위치 값. 저장이 끝나면(성공·실패 모두) 지워서 내 정보 값을 보인다 */
type Pending = { notifyAll?: boolean; notifyAiAlert?: boolean; aiConsent?: boolean }

/** 카드(레퍼런스 .card.list) */
function Section({ title, dim, children }: { title: string; dim?: boolean; children: ReactNode }) {
  return (
    <div className={`rounded-[18px] border border-line bg-surface px-[22px] py-1.5 shadow-card ${dim ? 'opacity-55' : ''}`}>
      <div className="pt-3 pb-0.5 text-[12px] font-bold text-muted">{title}</div>
      {children}
    </div>
  )
}

/** 누르면 화면·팝업을 여는 줄(레퍼런스 linkRow) */
function LinkRow({ title, desc, danger, onClick }: { title: string; desc?: string; danger?: boolean; onClick: () => void }) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="flex w-full items-center gap-3 border-0 border-t border-solid border-line bg-transparent py-[15px] text-left text-fg"
    >
      <div className="min-w-0 flex-1">
        <b className={danger ? 'text-danger' : undefined}>{title}</b>
        {desc && <div className="text-[12px] text-muted">{desc}</div>}
      </div>
      <span className="text-[13px] text-muted">›</span>
    </button>
  )
}

/** 켜고 끄는 줄(레퍼런스 prefRow·.toggle) */
function SwitchRow(props: {
  title: string
  desc: string
  on: boolean
  disabled: boolean
  /** AI 경고 알림이 막혔을 때 줄 전체를 흐리게 */
  faded?: boolean
  /** 로그인 전: 스위치를 흐리게 */
  guest?: boolean
  onToggle: () => void
}) {
  const { title, desc, on, disabled, faded, guest, onToggle } = props
  return (
    <div className={`flex items-center gap-3 border-t border-line py-[15px] ${faded ? 'opacity-45' : ''}`}>
      <div className="min-w-0 flex-1">
        <b>{title}</b>
        <div className="text-[12px] text-muted">{desc}</div>
      </div>
      <button
        type="button"
        role="switch"
        aria-checked={on}
        aria-label={title}
        disabled={disabled}
        onClick={onToggle}
        className={`relative h-[26px] w-[46px] flex-none rounded-[13px] border-0 transition-colors after:absolute after:top-[3px] after:size-5 after:rounded-full after:bg-white after:transition-[left] after:content-[''] disabled:cursor-not-allowed ${guest ? 'opacity-50' : ''} ${
          on ? 'bg-accent after:left-[23px]' : 'bg-line after:left-[3px]'
        }`}
      />
    </div>
  )
}

/** SET-001 설정 홈 (로그인 전·후) */
export default function SettingsPage() {
  const navigate = useNavigate()
  const toast = useToast()
  const goLogin = useGoLogin()
  const me = useMe()
  const notify = useChangeNotifySettings()
  const aiConsent = useChangeAiConsent()
  const [pending, setPending] = useState<Pending>({})
  const [popup, setPopup] = useState<Popup>(null)
  const withdrawalCheck = useMutation({
    mutationFn: checkWithdrawal,
    onSuccess: (result) => setPopup(result.canWithdraw ? 'withdraw' : 'withdrawBlocked'),
    onError: (e) => {
      if (!isExpired(e)) toast(RETRY)
    },
  })

  if (me.isError) return <ErrorPage onRetry={() => void me.refetch()} />
  if (me.isPending) {
    return (
      <>
        <PageHead title="설정" />
        <div className="flex flex-col items-center gap-2.5">
          <div className={`${SKELETON} size-[116px] rounded-full`} />
          <div className={`${SKELETON} h-6 w-[200px]`} />
        </div>
        <div className={`${SKELETON} h-[300px] w-full max-w-[680px] self-center`} />
      </>
    )
  }

  const user = me.data
  const guest = user === null
  const notifyAll = guest ? false : (pending.notifyAll ?? user.notifyAll)
  const notifyAiAlert = guest ? false : (pending.notifyAiAlert ?? user.notifyAiAlert)
  const consent = guest ? false : (pending.aiConsent ?? user.aiConsent)
  const closePopup = () => setPopup(null)

  /** 실패하면 먼저 보여 준 값을 지워 원래 값으로 되돌린다 */
  const failed = (e: Error) => {
    if (!isExpired(e)) toast(RETRY)
  }

  // 알림 두 스위치는 한 API(USR-06)로 저장하므로, 저장하는 동안 둘 다 막는다
  function saveNotify(next: { notifyAll: boolean; notifyAiAlert: boolean }, changedOn: boolean) {
    setPending((p) => ({ ...p, ...next }))
    notify.mutate(next, {
      onSuccess: () => toast(changedOn ? '켰어요' : '껐어요'),
      onError: failed,
      onSettled: () => setPending((p) => ({ aiConsent: p.aiConsent })),
    })
  }

  function saveConsent(next: boolean) {
    setPending((p) => ({ ...p, aiConsent: next }))
    aiConsent.mutate(next, {
      onSuccess: () => toast(next ? '켰어요' : '껐어요'),
      onError: failed,
      onSettled: () => setPending((p) => ({ notifyAll: p.notifyAll, notifyAiAlert: p.notifyAiAlert })),
    })
  }

  /** 로그인 전이면 로그인 화면으로(로그인하면 설정으로 돌아온다) */
  const loggedIn = (action: () => void) => () => (guest ? goLogin('/settings') : action())

  return (
    <>
      <PageHead title="설정" />
      <div className="flex flex-col items-center gap-2.5">
        <Avatar url={guest ? null : user.profileImageUrl} size={116} iconSize={54} />
        <b className="text-[18px]">{guest ? '로그인이 필요해요' : user.displayName}</b>
        <div className="text-[12px] text-muted">{guest ? '로그인하면 프로필과 설정을 바꿀 수 있어요' : user.email}</div>
        {guest && (
          <div className="flex gap-2">
            <button type="button" onClick={() => navigate('/login', { state: LOGIN_STATE })} className={`${BTN} ${PRIMARY}`}>
              로그인
            </button>
            <button type="button" onClick={() => navigate('/signup')} className={`${BTN} ${GHOST}`}>
              회원가입
            </button>
          </div>
        )}
      </div>
      <div className="flex w-full max-w-[680px] flex-col gap-4 self-center">
        <Section title="계정" dim={guest}>
          <LinkRow title="프로필 수정" desc="프로필 사진 · 닉네임 · 이름 · 전화번호" onClick={loggedIn(() => navigate('/settings/profile'))} />
          <LinkRow title="개인 정보 보기" desc="닉네임 · 이메일 · 가입일 · 챌린지 기록" onClick={loggedIn(() => setPopup('info'))} />
          <LinkRow title="비밀번호 변경" onClick={loggedIn(() => setPopup('password'))} />
        </Section>
        <Section title="알림" dim={guest}>
          <SwitchRow
            title="전체 알림 받기"
            desc="끄면 모든 알림을 받지 않아요"
            on={notifyAll}
            guest={guest}
            disabled={guest || notify.isPending}
            onToggle={() => saveNotify({ notifyAll: !notifyAll, notifyAiAlert: !notifyAll }, !notifyAll)}
          />
          <SwitchRow
            title="AI 경고 알림"
            desc={guest || notifyAll ? '지출 속도가 기간 진행보다 20%p 이상 빠를 때' : '전체 알림을 켜야 켤 수 있어요'}
            on={notifyAiAlert}
            guest={guest}
            disabled={guest || !notifyAll || notify.isPending}
            faded={!guest && !notifyAll}
            onToggle={() => saveNotify({ notifyAll, notifyAiAlert: !notifyAiAlert }, !notifyAiAlert)}
          />
        </Section>
        <Section title="개인정보" dim={guest}>
          <SwitchRow
            title="AI 분석을 위한 개인정보 수집 동의"
            desc="끄면 새로 질문하거나 리포트를 받을 수 없어요 · 지난 기록은 볼 수 있어요"
            on={consent}
            guest={guest}
            disabled={guest || aiConsent.isPending}
            onToggle={() => saveConsent(!consent)}
          />
          <LinkRow title="개인정보 처리방침" onClick={() => setPopup('policy')} />
          <LinkRow title="이용약관" onClick={() => setPopup('terms')} />
        </Section>
        <Section title="지원">
          <LinkRow title="고객 센터" desc="자주 묻는 질문 · 문의하기" onClick={() => setPopup('help')} />
          <LinkRow title="앱 정보" desc="버전 1.0 (체험판)" onClick={() => setPopup('version')} />
          {!guest && (
            <LinkRow
              title="회원 탈퇴"
              desc={withdrawalCheck.isPending ? '확인하는 중…' : undefined}
              danger
              onClick={() => {
                if (!withdrawalCheck.isPending) withdrawalCheck.mutate()
              }}
            />
          )}
        </Section>
      </div>

      {popup === 'info' && user && <ProfileInfoModal me={user} onClose={closePopup} />}
      {popup === 'password' && <PasswordChangeModal onClose={closePopup} />}
      {popup === 'policy' && <PrivacyPolicyModal onClose={closePopup} />}
      {popup === 'terms' && <TermsModal onClose={closePopup} />}
      {popup === 'help' && <HelpCenterModal onClose={closePopup} />}
      {popup === 'version' && <AppInfoModal onClose={closePopup} />}
      {popup === 'withdraw' && <WithdrawModal onClose={closePopup} onBlocked={() => setPopup('withdrawBlocked')} />}
      {popup === 'withdrawBlocked' && <WithdrawBlockedModal onClose={closePopup} />}
    </>
  )
}
