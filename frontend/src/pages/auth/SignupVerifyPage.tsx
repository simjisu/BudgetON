import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { authErrorName, clearSession, confirmAccount, resendCode } from '../../api/authApi'
import { ApiError } from '../../api/client'
import { clearSignUpDraft, getSignUpDraft } from '../../api/signUpSession'
import { ME_QUERY_KEY, registerMe } from '../../api/userApi'
import { useToast } from '../../components/toast/toastContext'
import AuthFrame from './AuthFrame'
import { AUTH_GHOST, AUTH_INPUT, AUTH_LABEL, AUTH_PRIMARY } from './authStyles'
import { safeReturnPath } from './loginState'
import type { LoginState } from './loginState'

const RETRY = '잠시 문제가 생겼어요. 다시 시도해 주세요.'
const RESEND_LABEL = '인증코드 다시 받기'
const COOLDOWN_SECONDS = 60

/** 로그인 화면에서 '가입 미완료'로 넘어왔을 때만 이메일이 state에 실려 온다(비밀번호는 없다) */
type VerifyState = LoginState & { email?: string }

/** SYS-003 회원가입 · 이메일 인증 */
export default function SignupVerifyPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const toast = useToast()
  const state = (useLocation().state ?? {}) as VerifyState
  // 가입 화면에서 왔으면 메모리의 입력값, 로그인 화면에서 왔으면 state의 이메일. 둘 다 없으면 새로 고침 등으로 사라진 것
  const draft = getSignUpDraft()
  const email = draft?.email ?? state.email ?? null
  const [code, setCode] = useState('')
  const [codeError, setCodeError] = useState('')
  const [formError, setFormError] = useState('')
  const [cooldown, setCooldown] = useState(draft ? COOLDOWN_SECONDS : 0)
  const confirmed = useRef(false)

  useEffect(() => {
    if (cooldown <= 0) return
    const timer = setTimeout(() => setCooldown((s) => s - 1), 1000)
    return () => clearTimeout(timer)
  }, [cooldown])

  const verify = useMutation({
    mutationFn: async (address: string) => {
      // 인증은 됐는데 가입 등록(USR-01)만 실패해 다시 누른 경우에는 인증을 건너뛴다
      if (!confirmed.current) {
        const result = await confirmAccount(address, code)
        confirmed.current = true
        if (result === 'LOGIN_NEEDED') return null
      }
      return registerMe()
    },
    onSuccess: (me) => {
      clearSignUpDraft()
      if (me === null) {
        toast('이메일 인증을 마쳤어요. 로그인해 주세요')
        navigate('/login', { replace: true, state: { from: state.from } })
        return
      }
      queryClient.clear()
      queryClient.setQueryData(ME_QUERY_KEY, me)
      toast(`${me.name} 님, 가입을 마쳤어요`)
      // 첫 방문 안내(SYS-008)는 내 정보의 guideDone이 false인 동안 화면 위에 뜬다
      navigate(safeReturnPath(state.from), { replace: true })
    },
    onError: (error) => {
      const name = authErrorName(error)
      if (name === 'CodeMismatchException') setCodeError('인증코드가 맞지 않아요. 다시 확인해 주세요')
      else if (name === 'ExpiredCodeException') setCodeError('인증코드가 만료됐어요. 인증코드를 다시 받아 주세요')
      else if (error instanceof ApiError && (error.code === 'EMAIL_DUPLICATED' || error.code === 'PHONE_DUPLICATED')) {
        // 인증 사이에 같은 이메일·전화번호로 먼저 가입한 경우: 1단계로 돌려보내 그 칸 밑에 보인다
        void clearSession()
        navigate('/signup', {
          replace: true,
          state: {
            from: state.from,
            fieldErrors: error.code === 'EMAIL_DUPLICATED'
              ? { email: '이미 가입된 이메일이에요' }
              : { phone: '이미 다른 계정에서 쓰는 전화번호예요' },
          },
        })
      } else setFormError(RETRY)
    },
  })

  const resend = useMutation({
    mutationFn: (address: string) => resendCode(address),
    onSuccess: () => {
      setCooldown(COOLDOWN_SECONDS)
      toast('인증코드를 다시 보냈어요 · 가장 최근 코드를 입력해 주세요')
    },
    onError: (error) => {
      const name = authErrorName(error)
      setFormError(name === 'LimitExceededException' || name === 'TooManyRequestsException' ? '잠시 후 다시 시도해 주세요' : RETRY)
    },
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    setCodeError('')
    setFormError('')
    if (email === null) return
    if (!/^\d{6}$/.test(code)) {
      setCodeError('6자리 인증코드를 입력해 주세요')
      return
    }
    verify.mutate(email)
  }

  if (email === null) {
    return (
      <AuthFrame>
        <h1 className="m-0 mb-2 text-[32px] font-bold tracking-[-.8px]">이메일 인증</h1>
        <p className="m-0 mb-6 text-[15px] text-muted">
          가입 정보가 사라졌어요. 화면을 새로 고치면 안전을 위해 입력한 정보를 지워요. 정보를 다시 입력해 주세요.
        </p>
        <Link to="/signup" state={{ from: state.from }} className={`${AUTH_PRIMARY} flex items-center justify-center no-underline`}>
          정보 다시 입력
        </Link>
      </AuthFrame>
    )
  }

  return (
    <AuthFrame>
      <form onSubmit={submit} noValidate>
        <div className="mb-5 flex gap-1.5" aria-hidden="true">
          <i className="h-1 flex-1 rounded-full bg-accent" />
          <i className="h-1 flex-1 rounded-full bg-accent" />
        </div>
        <h1 className="m-0 mb-2 text-[32px] font-bold tracking-[-.8px]">이메일 인증</h1>
        <p className="m-0 mb-[30px] text-[15px] text-muted">
          <b className="text-fg">{email}</b>로 인증코드를 보냈어요. 메일로 받은 6자리 코드를 입력해 주세요.
        </p>
        <div className="mb-[18px]">
          <label htmlFor="vfCode" className={AUTH_LABEL}>인증코드</label>
          <input
            id="vfCode"
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={6}
            placeholder="6자리 숫자"
            className={AUTH_INPUT}
            value={code}
            onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
            aria-invalid={codeError !== ''}
          />
          {codeError && <p className="m-0 mt-[7px] text-[13px] text-danger">{codeError}</p>}
        </div>
        <div className="mb-4 rounded-xl bg-sunk px-3.5 py-3 text-[13px] leading-[1.7] text-muted">
          메일은 보통 1~2분 안에 도착해요. <b>5분이 지나도 오지 않으면</b> 스팸함에서 no-reply@verificationemail.com을 확인하고
          [인증코드 다시 받기]를 눌러 주세요. 다시 받았다면 가장 최근에 받은 코드를 입력해 주세요.
        </div>
        <p className="m-0 min-h-[18px] text-[13px] text-danger" role="alert">{formError}</p>
        <button type="submit" disabled={verify.isPending} className={AUTH_PRIMARY}>인증하고 가입 완료</button>
        <button
          type="button"
          disabled={cooldown > 0 || resend.isPending || verify.isPending}
          className={AUTH_GHOST}
          onClick={() => {
            setFormError('')
            resend.mutate(email)
          }}
        >
          {cooldown > 0 ? `${RESEND_LABEL} (${cooldown}초)` : RESEND_LABEL}
        </button>
        <p className="m-0 mt-[22px] text-center text-[14px] text-muted">
          이메일 주소를 잘못 입력했나요?{' '}
          <Link to="/signup" state={{ from: state.from }} className="font-bold text-accent no-underline">정보 다시 입력</Link>
        </p>
      </form>
    </AuthFrame>
  )
}
