package com.aegis.user.repository;

import com.aegis.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Spring Data JPA repository for User entity operations.
 */
@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    Optional<User> findByWalletAddress(String walletAddress);

    Optional<User> findByWalletAddressIgnoreCase(String walletAddress);

    boolean existsByEmail(String email);

    boolean existsByWalletAddress(String walletAddress);
}
