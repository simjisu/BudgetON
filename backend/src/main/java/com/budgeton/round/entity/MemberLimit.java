package com.budgeton.round.entity;

import com.budgeton.common.entity.BaseTimeEntity;
import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.entity.RoomMember;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회차별 내 한도 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "member_limits")
public class MemberLimit extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "round_id")
	private Round round;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id")
	private RoomMember member;

	@Enumerated(EnumType.STRING)
	private LimitMode limitMode;

	private Long baseIncome;
	private Short ratio;
	private long limitAmount;

	@OneToMany(mappedBy = "limit", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<CategoryLimit> categoryLimits = new ArrayList<>();

	/** 한도 설정. categoryLimits는 카테고리별 한도 금액 */
	public static MemberLimit create(Round round, RoomMember member, LimitMode mode, Long baseIncome,
			Short ratio, long limitAmount, Map<Category, Long> categoryLimits) {
		MemberLimit limit = new MemberLimit();
		limit.round = round;
		limit.member = member;
		limit.limitMode = mode;
		limit.baseIncome = baseIncome;
		limit.ratio = ratio;
		limit.limitAmount = limitAmount;
		categoryLimits.forEach((category, amount) ->
				limit.categoryLimits.add(CategoryLimit.of(limit, category, amount)));
		return limit;
	}

	/**
	 * 한도 설정 바꾸기(LIM-02, 72시간 안). 행을 지우지 않고 고친다(지우면 alert_logs도 지워져 경고가 다시 간다).
	 * 카테고리 한도는 새 내용대로: 있던 카테고리는 금액만 바꾸고, 빠진 것은 지우고, 새 것은 더한다.
	 */
	public void change(LimitMode mode, Long baseIncome, Short ratio, long limitAmount,
			Map<Category, Long> newCategoryLimits) {
		this.limitMode = mode;
		this.baseIncome = baseIncome;
		this.ratio = ratio;
		this.limitAmount = limitAmount;
		categoryLimits.removeIf(categoryLimit -> !newCategoryLimits.containsKey(categoryLimit.getCategory()));
		newCategoryLimits.forEach((category, amount) -> categoryLimits.stream()
				.filter(categoryLimit -> categoryLimit.getCategory() == category)
				.findFirst()
				.ifPresentOrElse(categoryLimit -> categoryLimit.changeAmount(amount),
						() -> categoryLimits.add(CategoryLimit.of(this, category, amount))));
	}

	/**
	 * 한도 금액만 낮추기(LIM-03). 방식·기준 수입·비율·카테고리 한도는 그대로다.
	 * 지금보다 크면 INVALID_INPUT(올리기는 투표), 같으면 SAME_AS_CURRENT, 카테고리 한도 합계보다 작으면 LIMIT_BELOW_CATEGORY_SUM.
	 */
	public void lowerTo(long amount) {
		if (amount > limitAmount) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		if (amount == limitAmount) {
			throw new BusinessException(ErrorCode.SAME_AS_CURRENT);
		}
		long categorySum = categoryLimits.stream().mapToLong(CategoryLimit::getAmount).sum();
		if (amount < categorySum) {
			throw new BusinessException(ErrorCode.LIMIT_BELOW_CATEGORY_SUM);
		}
		this.limitAmount = amount;
	}

	/**
	 * 한도 올리기 투표가 통과했을 때(VOT-03·BT-02·DEM-03). 낮추기(lowerTo)처럼 방식·기준 수입·비율·카테고리 한도는 그대로다.
	 * 올릴 수 있는지(지금 한도 초과)는 투표를 올릴 때 검사했다.
	 */
	public void raiseTo(long amount) {
		this.limitAmount = amount;
	}

}
