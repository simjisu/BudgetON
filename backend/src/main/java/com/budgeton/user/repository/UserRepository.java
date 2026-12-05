package com.budgeton.user.repository;

import com.budgeton.user.entity.User;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

	Optional<User> findByCognitoSub(String cognitoSub);

}
