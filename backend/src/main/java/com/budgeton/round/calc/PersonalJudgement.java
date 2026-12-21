package com.budgeton.round.calc;

import com.budgeton.common.enums.Category;
import com.budgeton.round.entity.ResultType;
import java.util.Set;

/** 개인 판정 결과. result는 SUCCESS 또는 FAIL, exceededCategories는 한도를 넘은 카테고리 */
public record PersonalJudgement(ResultType result, Set<Category> exceededCategories) {
}
