package com.budgeton.ai.service;

import java.util.List;
import org.springframework.stereotype.Component;

/** 질문이 지난 30일과의 비교를 요청하는지(클래스설계서 9.3). 지난·저번·전달·비교·이전 낱말이 있으면 비교 질문으로 본다. */
@Component
public class ComparisonKeywordDetector {

	private static final List<String> KEYWORDS = List.of("지난", "저번", "전달", "비교", "이전");

	public boolean isComparison(String question) {
		if (question == null) {
			return false;
		}
		return KEYWORDS.stream().anyMatch(question::contains);
	}
}
