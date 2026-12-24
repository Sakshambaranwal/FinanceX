package com.sakshambaranwal.userservice.repository;
import com.sakshambaranwal.userservice.entity.User;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);
    Optional<User> findByUsernameIgnoreCase(String username);
    Optional<User> findByEmail(String email);
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByPhone(String phone);

    @Query(
        "SELECT u FROM User u WHERE u.phone IS NOT NULL AND (" +
        "u.phone = :normalized OR " +
        "REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(TRIM(u.phone), ' ', ''), '-', ''), '(', ''), ')', ''), '.', '') LIKE CONCAT('%', :suffix))"
    )
    List<User> findPhoneCandidates(@Param("normalized") String normalized, @Param("suffix") String suffix);
}
