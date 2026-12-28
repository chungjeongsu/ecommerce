package com.ecommerce.project.user.internal.application;
import com.ecommerce.project.global.exception.BusinessException;
import com.ecommerce.project.user.internal.application.command.RegisterUserCommand;
import com.ecommerce.project.user.internal.application.result.RegisterUserResult;
import com.ecommerce.project.user.internal.application.usecase.RegisterUserUseCase;
import com.ecommerce.project.user.internal.domain.*;
import com.ecommerce.project.user.internal.exception.UserErrorCode;
import com.ecommerce.project.user.internal.persist.UserRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
@Service
@Validated
@RequiredArgsConstructor
public class RegisterUserUseCaseImpl implements RegisterUserUseCase {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public RegisterUserResult execute(final RegisterUserCommand command) {
        List<User> users = userRepository.findAllByEmailForUpdate(command.email()); // 이메일별 변경 직렬화
        ensureRegistrationAllowed(users, command.role());
        String hash = passwordEncoder.encode(command.password());
        User user = User.of(command.name(), command.email(), hash, command.role());
        User saved = saveUser(user);
        return toResult(saved);
    }

    private void ensureRegistrationAllowed(List<User> users, UserRole role) {
        if (users.stream().anyMatch(user -> user.getStatus() == UserStatus.WITHDRAWN)) {
            throw new BusinessException(UserErrorCode.WITHDRAWN_EMAIL);
        }
        if (users.stream().anyMatch(user -> user.getRole() == role)) {
            throw new BusinessException(UserErrorCode.DUPLICATE_USER);
        }
    }

    private User saveUser(User user) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && violation.getConstraintName() != null
                        && violation.getConstraintName().replace("`", "").matches("(?i)(?:.*\\.)?uk_users_email_role")) {
                    throw new BusinessException(UserErrorCode.DUPLICATE_USER);
                }
            }
            throw exception;
        }
    }

    private RegisterUserResult toResult(User user) {
        return new RegisterUserResult(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.getStatus());
    }
}
