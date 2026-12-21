package com.budgeton.expense.event;

import java.time.LocalDate;
import java.util.Set;

/**
 * 지출이 저장·수정·삭제됐다는 알림(EV-01). ExpenseService가 트랜잭션 안에서 발행하고, 받는 쪽은 커밋 뒤 처리한다.
 * dates: 작성은 작성한 날짜, 수정은 수정 전·후 날짜, 삭제는 삭제한 날짜.
 */
public record ExpenseChangedEvent(Long userId, Set<LocalDate> dates) {
}
