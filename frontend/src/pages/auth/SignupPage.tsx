import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { checkAvailability } from '../../api/accountApi'
import { authErrorName, signUpAccount } from '../../api/authApi'
import { ApiError } from '../../api/client'
import { getSignUpDraft, setSignUpDraft } from '../../api/signUpSession'
import { useMe } from '../../api/userApi'
import PrivacyPolicyModal from '../settings/PrivacyPolicyModal'
import TermsModal from '../settings/TermsModal'
import AuthFrame from './AuthFrame'
import { AUTH_INPUT, AUTH_LABEL, AUTH_PRIMARY } from './authStyles'
import { safeReturnPath } from './loginState'
import type { LoginState } from './loginState'
import { EMAIL_HINT, PASSWORD_HINT, PHONE_HINT, phoneDigits, validateSignup } from './signupForm'
import type { FieldErrors, FieldKey } from './signupForm'

const RETRY = '잠시 문제가 생겼어요. 다시 시도해 주세요.'
const RATE_LIMITED = '잠시 후 다시 시도해 주세요'
const CONSENT_REQUIRED = '필수 항목에 모두 동의해 주세요'
const EMAIL_TAKEN = '이미 가입된 이메일이에요'
const PHONE_TAKEN = '이미 다른 계정에서 쓰는 전화번호예요'

/** SYS-003에서 가입 등록(USR-01)이 중복으로 돌아오면 칸 밑 오류를 달고 이 화면으로 온다 */
type SignupState = LoginState & { fieldErrors?: FieldErrors }

type Outcome = { conflict: FieldErrors } | { conflict?: undefined }

/** SYS-002 회원가입 · 정보 입력 */
export default function SignupPage() {
  const navigate = useNavigate()
  const me = useMe()
  const state = (useLocation().state ?? {}) as SignupState
  const draft = getSignUpDraft()
  const [email, setEmail] = useState(draft?.email ?? '')
  const [password, setPassword] = useState('')
  const [passwordCheck, setPasswordCheck] = useState('')
  const [name, setName] = useState(draft?.name ?? '')
  const [nickname, setNickname] = useState(draft?.nickname ?? '')
  const [phone, setPhone] = useState(draft?.phone ?? '')
  const [agreed, setAgreed] = useState([false, false, false])
  const [errors, setErrors] = useState<FieldErrors>(state.fieldErrors ?? {})
  const [formError, setFormError] = useState('')
  const [viewer, setViewer] = useState<'terms' | 'policy' | null>(null)
  const inviteReturn = safeReturnPath(state.from).startsWith('/join/')

  const mutation = useMutation({
    mutationFn: async (): Promise<Outcome> => {
      const digits = phoneDigits(phone.trim())
      const { emailAvailable, phoneAvailable } = await checkAvailability(email.trim(), digits)
      if (!emailAvailable || !phoneAvailable) {
        return { conflict: { ...(emailAvailable ? {} : { email: EMAIL_TAKEN }), ...(phoneAvailable ? {} : { phone: PHONE_TAKEN }) } }
      }
      await signUpAccount({ email: email.trim(), password, name: name.trim(), phone: digits, nickname: nickname.trim() })
      setSignUpDraft({ email: email.trim(), name: name.trim(), nickname: nickname.trim(), phone: phone.trim() })
      return {}
    },
    onSuccess: (outcome) => {
      if (outcome.conflict) {
        setErrors(outcome.conflict)
        return
      }
      navigate('/signup/verify', { state: { from: state.from } })
    },
    onError: (error) => {
      const cognito = authErrorName(error)
      if (cognito === 'UsernameExistsException') setErrors({ email: EMAIL_TAKEN })
      else if (cognito === 'InvalidPasswordException') setErrors({ password: PASSWORD_HINT })
      else if (error instanceof ApiError && error.code === 'RATE_LIMITED') setFormError(RATE_LIMITED)
      else setFormError(RETRY)
    },
  })

  function toggleAll(checked: boolean) {
    setAgreed([checked, checked, checked])
  }

  function toggleOne(index: number, checked: boolean) {
    setAgreed((prev) => prev.map((value, i) => (i === index ? checked : value)))
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    setErrors({})
    setFormError('')
    const found = validateSignup({ email, password, passwordCheck, name, nickname, phone })
    if (Object.keys(found).length > 0) {
      setErrors(found)
      return
    }
    if (!agreed.every(Boolean)) {
      setFormError(CONSENT_REQUIRED)
      return
    }
    mutation.mutate()
  }

  const hint = (key: FieldKey, normal: string) => (
    <p className={`m-0 mt-[7px] text-[13px] ${errors[key] ? 'text-danger' : 'text-muted'}`}>{errors[key] ?? normal}</p>
  )
  const invalid = (key: FieldKey) => errors[key] !== undefined

  // 가입 화면은 로그인 전 전용: 이미 로그인한 사람은 홈으로 보낸다
  if (me.data) return <Navigate to="/" replace />

  return (
    <AuthFrame>
      <form onSubmit={submit} noValidate>
        <div className="mb-5 flex gap-1.5" aria-hidden="true">
          <i className="h-1 flex-1 rounded-full bg-accent" />
          <i className="h-1 flex-1 rounded-full bg-line" />
        </div>
        <h1 className="m-0 mb-2 text-[32px] font-bold tracking-[-.8px]">회원가입</h1>
        <p className="m-0 mb-[30px] text-[15px] text-muted">정보를 입력하고 가입하기를 누르면 이메일로 인증코드를 보내 드려요.</p>
        {inviteReturn && (
          <div className="-mt-3.5 mb-[22px] rounded-xl bg-accent-soft px-3.5 py-3 text-[12px]">
            초대 링크로 들어왔어요. 가입과 이메일 인증을 마치면 바로 챌린지 참여 여부를 물어봐요.
          </div>
        )}
        <div className="mb-[18px]">
          <label htmlFor="suEmail" className={AUTH_LABEL}>아이디 (이메일)</label>
          <input id="suEmail" type="email" autoComplete="username" placeholder="example@email.com" className={AUTH_INPUT}
            value={email} onChange={(e) => setEmail(e.target.value)} aria-invalid={invalid('email')} />
          {hint('email', EMAIL_HINT)}
        </div>
        <div className="mb-[18px]">
          <label htmlFor="suPw" className={AUTH_LABEL}>비밀번호</label>
          <input id="suPw" type="password" autoComplete="new-password" className={AUTH_INPUT}
            value={password} onChange={(e) => setPassword(e.target.value)} aria-invalid={invalid('password')} />
          {hint('password', PASSWORD_HINT)}
        </div>
        <div className="mb-[18px]">
          <label htmlFor="suPw2" className={AUTH_LABEL}>비밀번호 확인</label>
          <input id="suPw2" type="password" autoComplete="new-password" className={AUTH_INPUT}
            value={passwordCheck} onChange={(e) => setPasswordCheck(e.target.value)} aria-invalid={invalid('passwordCheck')} />
          {hint('passwordCheck', '')}
        </div>
        <div className="mb-[18px] flex gap-3">
          <div className="flex-1">
            <label htmlFor="suName" className={AUTH_LABEL}>이름</label>
            <input id="suName" maxLength={20} placeholder="최대 20자" autoComplete="name" className={AUTH_INPUT}
              value={name} onChange={(e) => setName(e.target.value)} aria-invalid={invalid('name')} />
            {hint('name', '')}
          </div>
          <div className="flex-1">
            <label htmlFor="suNick" className={AUTH_LABEL}>닉네임 <span className="font-normal text-muted">(선택)</span></label>
            <input id="suNick" maxLength={12} placeholder="최대 12자 · 비우면 이름으로 표시" className={AUTH_INPUT}
              value={nickname} onChange={(e) => setNickname(e.target.value)} />
          </div>
        </div>
        <div className="mb-[18px]">
          <label htmlFor="suPhone" className={AUTH_LABEL}>전화번호</label>
          <input id="suPhone" inputMode="tel" autoComplete="tel" placeholder="010-0000-0000" className={AUTH_INPUT}
            value={phone} onChange={(e) => setPhone(e.target.value)} aria-invalid={invalid('phone')} />
          {hint('phone', PHONE_HINT)}
        </div>
        <div className="mb-3 flex flex-col gap-2.5 rounded-xl bg-sunk px-4 py-3.5 text-[14px]">
          <label className="flex cursor-pointer items-center gap-2.5 font-bold">
            <input type="checkbox" className="size-5 accent-accent" checked={agreed.every(Boolean)} onChange={(e) => toggleAll(e.target.checked)} />
            전체 동의
          </label>
          <label className="flex cursor-pointer items-center gap-2.5">
            <input type="checkbox" className="size-5 accent-accent" checked={agreed[0]} onChange={(e) => toggleOne(0, e.target.checked)} />
            [필수] 만 14세 이상입니다
          </label>
          <div className="flex items-center gap-2.5">
            <label className="flex cursor-pointer items-center gap-2.5">
              <input type="checkbox" className="size-5 accent-accent" checked={agreed[1]} onChange={(e) => toggleOne(1, e.target.checked)} />
              [필수] 이용약관 동의
            </label>
            <button type="button" className="ml-auto border-0 bg-transparent text-[13px] text-muted underline" onClick={() => setViewer('terms')}>보기</button>
          </div>
          <div className="flex items-center gap-2.5">
            <label className="flex cursor-pointer items-center gap-2.5">
              <input type="checkbox" className="size-5 accent-accent" checked={agreed[2]} onChange={(e) => toggleOne(2, e.target.checked)} />
              [필수] 개인정보 수집·이용 동의
            </label>
            <button type="button" className="ml-auto border-0 bg-transparent text-[13px] text-muted underline" onClick={() => setViewer('policy')}>보기</button>
          </div>
        </div>
        <p className="m-0 min-h-[18px] text-[13px] text-danger" role="alert">{formError}</p>
        <button type="submit" disabled={mutation.isPending} className={AUTH_PRIMARY}>
          가입하기 (인증코드 받기)
        </button>
        <p className="m-0 mt-[22px] text-center text-[14px] text-muted">
          이미 계정이 있으신가요?{' '}
          <Link to="/login" state={{ from: state.from }} className="font-bold text-accent no-underline">로그인하기</Link>
        </p>
      </form>
      {viewer === 'terms' && <TermsModal onClose={() => setViewer(null)} />}
      {viewer === 'policy' && <PrivacyPolicyModal onClose={() => setViewer(null)} />}
    </AuthFrame>
  )
}
