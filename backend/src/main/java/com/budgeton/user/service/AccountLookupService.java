package com.budgeton.user.service;

import com.budgeton.common.dto.FieldErrorDto;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.user.dto.AccountAvailabilityRequestDto;
import com.budgeton.user.dto.AccountAvailabilityResponseDto;
import com.budgeton.user.repository.UserRepository;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 가입 전 중복 확인(ACC-02). 확정 검사는 USR-01에서 다시 한다. */
@Service
public class AccountLookupService {

	private static final Pattern PHONE = Pattern.compile("^01\\d{8,9}$");

	private final UserRepository userRepository;

	public AccountLookupService(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	/** 이메일·전화번호가 이미 users에 있는지. 하이픈·공백을 뺀 전화번호로 본다. */
	@Transactional(readOnly = true)
	public AccountAvailabilityResponseDto checkAvailability(AccountAvailabilityRequestDto request) {
		String phone = request.phone().replaceAll("[-\\s]", "");
		if (!PHONE.matcher(phone).matches()) {
			throw new BusinessException(ErrorCode.INVALID_INPUT,
					List.of(new FieldErrorDto("phone", "전화번호를 확인해 주세요", "FORMAT")));
		}
		return new AccountAvailabilityResponseDto(
				!userRepository.existsByEmail(request.email()),
				!userRepository.existsByPhone(phone));
	}
}
