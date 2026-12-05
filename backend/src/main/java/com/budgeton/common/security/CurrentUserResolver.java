package com.budgeton.common.security;

import com.budgeton.user.repository.UserRepository;
import java.util.Optional;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** 토큰의 sub로 users 행을 찾는다. */
@Component
public class CurrentUserResolver {

	private final UserRepository userRepository;

	public CurrentUserResolver(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	public Optional<CurrentUser> find(Jwt jwt) {
		return userRepository.findByCognitoSub(jwt.getSubject())
				.map(user -> new CurrentUser(user.getId(), jwt.getSubject(), jwt.getTokenValue()));
	}

}
