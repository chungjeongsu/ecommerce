package com.ecommerce.project.user.internal.persist;

import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
    java.util.Optional<User> findByEmailAndRole(String email, UserRole role);

    // 가입과 탈퇴는 같은 이메일의 행을 ID 오름차순으로 잠근다.
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from User u where u.email = :email order by u.id")
    java.util.List<User> findAllByEmailForUpdate(@org.springframework.data.repository.query.Param("email") String email);

    boolean existsByEmailAndStatus(String email, com.ecommerce.project.user.internal.domain.UserStatus status);

    boolean existsByEmailAndRole(String email, UserRole role);
}
