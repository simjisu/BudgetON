import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useToast } from '../../../components/toast/toastContext'
import { RETRY } from '../entry/entryText'
import { BTN_SM, GHOST } from '../public/styles'

type Props = { label: string; action: () => Promise<void> }

/**
 * 시연 버튼 하나. 성공하든 실패하든 화면 데이터를 모두 다시 불러온다
 * (방 화면·챌린지 홈·홈 카드·알림이 함께 바뀐다. ROUND_JUDGING이면 다시 불러온 방 화면이 판정 대기 잠금을 보여 준다).
 */
export default function DemoButton({ label, action }: Props) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const run = useMutation({
    mutationFn: action,
    onError: () => toast(RETRY),
    onSettled: () => queryClient.invalidateQueries(),
  })
  return (
    <button type="button" className={`${BTN_SM} ${GHOST}`} disabled={run.isPending} onClick={() => run.mutate()}>
      {label}
    </button>
  )
}
