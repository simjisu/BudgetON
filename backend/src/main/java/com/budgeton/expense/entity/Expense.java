package com.budgeton.expense.entity;

import com.budgeton.common.entity.BaseTimeEntity;
import com.budgeton.common.enums.Category;
import com.budgeton.user.entity.User;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "expenses")
public class Expense extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	private User user;

	private LocalDate spentOn;

	@Enumerated(EnumType.STRING)
	private Category category;

	private String subCategory;

	private long amount;

	/** 가계부 작성 */
	public static Expense create(User user, LocalDate spentOn, Category category, String subCategory,
			long amount) {
		Expense expense = new Expense();
		expense.user = user;
		expense.spentOn = spentOn;
		expense.category = category;
		expense.subCategory = subCategory;
		expense.amount = amount;
		return expense;
	}

	/** 가계부 수정 */
	public void update(LocalDate spentOn, Category category, String subCategory, long amount) {
		this.spentOn = spentOn;
		this.category = category;
		this.subCategory = subCategory;
		this.amount = amount;
	}

	public boolean isOwnedBy(Long userId) {
		return user.getId().equals(userId);
	}

}
