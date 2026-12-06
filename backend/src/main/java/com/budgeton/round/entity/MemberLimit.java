package com.budgeton.round.entity;

import com.budgeton.common.entity.BaseTimeEntity;
import com.budgeton.common.enums.Category;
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

}
