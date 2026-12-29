package com.ecommerce.project.user.internal.persist;

import com.ecommerce.project.user.internal.domain.User;
import com.ecommerce.project.user.internal.domain.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {
    java.util.Optional<User> findByEmailAndRole(String email, UserRole role);

    // 잠금 전 식별용 조회는 Entity를 로딩하지 않아 잠금 후 최신 상태를 읽는다.
    @org.springframework.data.jpa.repository.Query("select u.email from User u where u.id = :userId")
    java.util.Optional<String> findEmailById(@org.springframework.data.repository.query.Param("userId") Long userId);

    // 가입과 탈퇴는 같은 이메일의 행을 ID 오름차순으로 잠근다.
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from User u where u.email = :email order by u.id")
    java.util.List<User> findAllByEmailForUpdate(@org.springframework.data.repository.query.Param("email") String email);

    // 단일 계정 변경은 이 행만 잠그고 이메일/다른 사용자 잠금을 추가로 얻지 않는다.
    // 여러 계정이 필요한 가입·탈퇴는 이메일 조회의 ID 오름차순을 먼저 따른다.
    // 탈퇴 역시 동일 행 잠금을 보유하므로 대기 후 최신 상태를 검사해 늦은 덮어쓰기를 막는다.
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select u from User u where u.id = :userId")
    java.util.Optional<User> findByIdForUpdate(@org.springframework.data.repository.query.Param("userId") Long userId);

    boolean existsByEmailAndStatus(String email, com.ecommerce.project.user.internal.domain.UserStatus status);

    boolean existsByEmailAndRole(String email, UserRole role);
}
