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

	/**
	 * 회원 행을 잠그고 읽는다(트랜잭션이 끝날 때까지). @Transactional 안에서만 부른다.
	 * 잠금 순서는 users → rooms → rounds → votes.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from User u where u.id = :id")
	Optional<User> findByIdForUpdate(@Param("id") Long id);

}
