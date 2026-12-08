package com.budgeton.room.dto;

import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.RoomType;
import com.budgeton.round.dto.MyLimitRequestDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * ROM-01 방 만들기.
 * 방 종류·한도 방식에 따라 달라지는 검사(fixedLimit·참여 수입 범위·시작일·태그 중복)는 RoomCreateService가 한다.
 */
public record RoomCreateRequestDto(
		@NotBlank @Size(max = 20) String name,
		@NotNull RoomType roomType,
		@NotNull LimitMethod limitMethod,
		@Min(10_000) @Max(10_000_000) Long fixedLimit,
		@Min(0) @Max(5_000_000) Long incomeMin,
		@Min(0) @Max(5_000_000) Long incomeMax,
		@NotNull @Min(2) @Max(8) Integer capacity,
		@NotNull LocalDate startDate,
		@Size(max = 5) List<@NotBlank @Size(max = 10) @Pattern(regexp = "[^#]*") String> tags,
		@Size(max = 5) List<@NotBlank @Size(max = 40) String> rules,
		@NotNull @Valid MyLimitRequestDto myLimit) {

	/** 태그·규칙을 보내지 않으면 빈 목록으로 둔다. */
	public RoomCreateRequestDto {
		if (tags == null) {
			tags = List.of();
		}
		if (rules == null) {
			rules = List.of();
		}
	}

}
