package com.budgeton.round.service;

import com.budgeton.common.enums.Category;
import com.budgeton.round.calc.InviteCodeGenerator;
import com.budgeton.round.entity.CategoryLimit;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 회차 넘기기: 다음 회차 만들기와 한도 복사(DB 설계 설명 7.2·8.3) */
@Service
public class RoundLifecycleService {

	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final InviteCodeGenerator inviteCodeGenerator;

	public RoundLifecycleService(RoundRepository roundRepository, MemberLimitRepository memberLimitRepository,
			InviteCodeGenerator inviteCodeGenerator) {
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.inviteCodeGenerator = inviteCodeGenerator;
	}

	/**
	 * 다음 회차(시작일 = 이전 종료일 + 1, 초대방이면 새 초대 코드)를 만들고,
	 * 지금 참여 중인 사람의 한도(방식·기준 수입·비율·금액·카테고리 한도)를 그대로 복사한다.
	 * 판정 트랜잭션 안에서 부른다.
	 */
	@Transactional
	public Round openNextRound(Round prev, List<MemberLimit> activeLimits) {
		String inviteCode = prev.getRoom().isPublic() ? null
				: inviteCodeGenerator.generate(roundRepository::existsByInviteCode);
		Round next = roundRepository.save(Round.next(prev, inviteCode));
		for (MemberLimit limit : activeLimits) {
			Map<Category, Long> categoryLimits = limit.getCategoryLimits().stream()
					.collect(Collectors.toMap(CategoryLimit::getCategory, CategoryLimit::getAmount));
			memberLimitRepository.save(MemberLimit.create(next, limit.getMember(), limit.getLimitMode(),
					limit.getBaseIncome(), limit.getRatio(), limit.getLimitAmount(), categoryLimits));
		}
		return next;
	}

}
