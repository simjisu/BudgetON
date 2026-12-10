package com.budgeton.room.dto;

import com.budgeton.room.entity.LimitMethod;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * PUB-01 공개방 검색 조건(Query). 10만 원 단위·하한 ≤ 상한은 PublicRoomSearchService가 검사한다.
 * 보내지 않은 값: tags=[], onlyJoinable=false, page=0, size=20
 */
public record PublicRoomSearchRequestDto(
		@Size(max = 5) List<@NotBlank @Size(max = 10) String> tags,
		@Min(0) Long income,
		@Min(0) @Max(5_000_000) Long incomeMin,
		@Min(0) @Max(5_000_000) Long incomeMax,
		LimitMethod limitMethod,
		Boolean onlyJoinable,
		@Min(0) Integer page,
		@Min(1) @Max(50) Integer size) {

	public PublicRoomSearchRequestDto {
		if (tags == null) {
			tags = List.of();
		}
		if (onlyJoinable == null) {
			onlyJoinable = false;
		}
		if (page == null) {
			page = 0;
		}
		if (size == null) {
			size = 20;
		}
	}

}
