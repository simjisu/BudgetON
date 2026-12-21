package com.budgeton.user.repository;

import com.budgeton.user.entity.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByCognitoSub(String cognitoSub);

	/** 가입 등록(USR-01) 중복 확인 */
	boolean existsByEmail(String email);

	/** 가입 등록(USR-01) 중복 확인 */
	boolean existsByPhone(String phone);

	/** 다른 회원이 쓰는 전화번호인지(USR-03). 본인이 지금 쓰는 번호는 제외하려고 본인 id를 뺀다. */
	boolean existsByPhoneAndIdNot(String phone, Long id);

	/**
	 * 회원 행을 잠그고 읽는다(트랜잭션이 끝날 때까지). @Transactional 안에서만 부른다.
	 * 잠금 순서는 users → rooms → rounds → votes.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from User u where u.id = :id")
	Optional<User> findByIdForUpdate(@Param("id") Long id);

}
