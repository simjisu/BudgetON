package com.budgeton.user.service;

import com.budgeton.common.config.BudgetOnProperties;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.dto.FieldErrorDto;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.infra.CognitoClient;
import com.budgeton.common.infra.CognitoUserAttributes;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.user.dto.MeResponseDto;
import com.budgeton.user.dto.UserRegisterRequestDto;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 회원. 가입 등록(USR-01)과 내 정보(USR-02). */
@Service
public class UserService {

	private final UserRepository userRepository;
	private final RoomMemberRepository roomMemberRepository;
	private final RoundResultRepository roundResultRepository;
	private final ProfileImageService profileImageService;
	private final BudgetOnProperties properties;
	private final CognitoClient cognitoClient;
	private final Clock clock;

	private static final Pattern PHONE = Pattern.compile("^01\\d{8,9}$");
	private static final UserRegisterRequestDto EMPTY_REQUEST = new UserRegisterRequestDto(null, null, null, null);

	public UserService(UserRepository userRepository, RoomMemberRepository roomMemberRepository,
			RoundResultRepository roundResultRepository, ProfileImageService profileImageService,
			BudgetOnProperties properties, CognitoClient cognitoClient, Clock clock) {
		this.userRepository = userRepository;
		this.roomMemberRepository = roomMemberRepository;
		this.roundResultRepository = roundResultRepository;
		this.profileImageService = profileImageService;
		this.properties = properties;
		this.cognitoClient = cognitoClient;
		this.clock = clock;
	}

	/** USR-01 결과. created가 true면 201, 이미 등록돼 있었으면 200. */
	public record Registration(MeResponseDto me, boolean created) {
	}

	/**
	 * USR-01 가입 등록. 이미 등록된 회원이면 Cognito를 부르지 않고 그대로 돌려준다(멱등).
	 * 트랜잭션을 걸지 않는다: Cognito 호출은 트랜잭션 밖에서 하고, 쓰기는 saveAndFlush 하나(자체 트랜잭션)다.
	 * 저장이 UNIQUE에 걸리면 그 트랜잭션이 끝난 뒤 다시 조회해 같은 회원의 동시 등록(200)과
	 * 다른 회원과의 이메일·전화번호 중복을 나눈다.
	 */
	public Registration register(String cognitoSub, String accessToken, UserRegisterRequestDto request) {
		Optional<User> registered = userRepository.findByCognitoSub(cognitoSub);
		if (registered.isPresent()) {
			return new Registration(getMe(registered.get().getId()), false);
		}
		CognitoUserAttributes cognito = cognitoClient.getUserAttributes(accessToken);
		UserRegisterRequestDto body = request == null ? EMPTY_REQUEST : request;
		String name = body.name() != null ? body.name() : cognito.name();
		String phone = body.phone() != null ? digits(body.phone()) : fromInternational(cognito.phoneNumber());
		String nickname = emptyToNull(body.nickname() != null ? body.nickname() : cognito.nickname());
		validate(name, phone, nickname);

		if (userRepository.existsByEmail(cognito.email())) {
			throw new BusinessException(ErrorCode.EMAIL_DUPLICATED);
		}
		if (userRepository.existsByPhone(phone)) {
			throw phoneDuplicated();
		}
		User user;
		try {
			user = userRepository.saveAndFlush(User.create(cognitoSub, cognito.email(), name, nickname, phone,
					OffsetDateTime.now(clock)));
		} catch (DataIntegrityViolationException e) {
			Optional<User> concurrent = userRepository.findByCognitoSub(cognitoSub);
			if (concurrent.isPresent()) {
				return new Registration(getMe(concurrent.get().getId()), false);
			}
			if (userRepository.existsByEmail(cognito.email())) {
				throw new BusinessException(ErrorCode.EMAIL_DUPLICATED);
			}
			if (userRepository.existsByPhone(phone)) {
				throw phoneDuplicated();
			}
			throw e;
		}
		return new Registration(getMe(user.getId()), true);
	}

	/**
	 * USR-02 내 정보. USR-03·06·07도 값을 바꾼 뒤 같은 트랜잭션에서 이 메서드로 응답을 만든다.
	 * 참여 중인 방 수는 나간 방을 빼고, 성공한 챌린지 수는 결과가 SUCCESS인 것만 센다.
	 */
	@Transactional(readOnly = true)
	public MeResponseDto getMe(Long userId) {
		User user = userRepository.findById(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED));
		return MeResponseDto.of(user,
				profileImageService.urlOf(user.getProfileImageKey()),
				properties.isDemoAccount(user.getEmail()),
				Math.toIntExact(roomMemberRepository.countActiveByUserId(userId)),
				Math.toIntExact(roundResultRepository.countByUserIdAndResult(userId, ResultType.SUCCESS)));
	}

	/** USR-08 첫 방문 안내 완료. 이미 완료였어도 그대로 성공(멱등). */
	@Transactional
	public void completeGuide(Long userId) {
		User user = userRepository.findById(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED));
		user.completeGuide();
	}

	/** 이름 1~20자, 전화번호 ^01\d{8,9}$, 닉네임 0~12자. Cognito에서 읽은 값도 같은 규칙. */
	private void validate(String name, String phone, String nickname) {
		List<FieldErrorDto> errors = new ArrayList<>();
		if (name == null) {
			errors.add(new FieldErrorDto("name", "필수 값입니다", "REQUIRED"));
		} else if (name.isEmpty()) {
			errors.add(new FieldErrorDto("name", "1~20자로 입력해 주세요", "OUT_OF_RANGE"));
		} else if (name.length() > 20) {
			errors.add(new FieldErrorDto("name", "1~20자로 입력해 주세요", "TOO_LONG"));
		}
		if (phone == null) {
			errors.add(new FieldErrorDto("phone", "필수 값입니다", "REQUIRED"));
		} else if (!PHONE.matcher(phone).matches()) {
			errors.add(new FieldErrorDto("phone", "형식이 올바르지 않습니다", "FORMAT"));
		}
		if (nickname != null && nickname.length() > 12) {
			errors.add(new FieldErrorDto("nickname", "12자 이내로 입력해 주세요", "TOO_LONG"));
		}
		if (!errors.isEmpty()) {
			throw new BusinessException(ErrorCode.INVALID_INPUT, errors);
		}
	}

	private static BusinessException phoneDuplicated() {
		return new BusinessException(ErrorCode.PHONE_DUPLICATED,
				List.of(new FieldErrorDto("phone", "이미 다른 계정에서 쓰는 전화번호예요", "PHONE_DUPLICATED")));
	}

	/** 하이픈·공백을 뺀다 */
	private static String digits(String phone) {
		return phone.replaceAll("[-\\s]", "");
	}

	/** Cognito 전화번호 +821012345678 → 01012345678 */
	private static String fromInternational(String phoneNumber) {
		if (phoneNumber == null) {
			return null;
		}
		return phoneNumber.startsWith("+82") ? "0" + phoneNumber.substring(3) : phoneNumber;
	}

	private static String emptyToNull(String value) {
		return value == null || value.isEmpty() ? null : value;
	}
}
