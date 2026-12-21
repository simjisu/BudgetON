package com.budgeton.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ComparisonKeywordDetectorTest {

	final ComparisonKeywordDetector detector = new ComparisonKeywordDetector();

	@Test
	void 지난_저번_전달_비교_이전_낱말이_있으면_비교_질문이다() {
		assertThat(detector.isComparison("지난 30일보다 얼마나 썼어?")).isTrue();
		assertThat(detector.isComparison("저번 달이랑 어때?")).isTrue();
		assertThat(detector.isComparison("전달 대비 식비가 늘었어?")).isTrue();
		assertThat(detector.isComparison("작년과 비교해 줘")).isTrue();
		assertThat(detector.isComparison("이전보다 나아졌나요")).isTrue();
	}

	@Test
	void 비교_낱말이_없으면_비교_질문이_아니다() {
		assertThat(detector.isComparison("남은 기간 하루 평균 얼마까지 쓸 수 있어?")).isFalse();
		assertThat(detector.isComparison("절약 방법 알려줘")).isFalse();
	}

	@Test
	void 빈_질문이나_null은_비교_질문이_아니다() {
		assertThat(detector.isComparison("")).isFalse();
		assertThat(detector.isComparison(null)).isFalse();
	}
}
