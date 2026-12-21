package com.budgeton.round.calc;

import java.security.SecureRandom;
import java.util.function.Predicate;
import org.springframework.stereotype.Component;

/** 초대 코드: 영어 대문자·숫자 6자리. 이미 쓰인 코드면 다시 만든다. */
@Component
public class InviteCodeGenerator {

	private static final String CHARACTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
	private static final int LENGTH = 6;

	private final SecureRandom random = new SecureRandom();

	/** inUse: 이미 쓰인 코드인지 확인하는 방법(예: RoundRepository::existsByInviteCode) */
	public String generate(Predicate<String> inUse) {
		String code;
		do {
			code = randomCode();
		} while (inUse.test(code));
		return code;
	}

	private String randomCode() {
		StringBuilder code = new StringBuilder(LENGTH);
		for (int i = 0; i < LENGTH; i++) {
			code.append(CHARACTERS.charAt(random.nextInt(CHARACTERS.length())));
		}
		return code.toString();
	}

}
