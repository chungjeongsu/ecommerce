package com.ecommerce.project.user.internal.config;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import static org.junit.jupiter.api.Assertions.*;
class PasswordConfigTest {
    @Test
    @DisplayName("같은 비밀번호도 솔트에 따라 다른 BCrypt 해시를 생성한다")
    void salted_password_matches() {
        // given
        var encoder = new PasswordConfig().passwordEncoder();
        // when
        String first = encoder.encode("1234567");
        String second = encoder.encode("1234567");
        // then
        assertNotEquals(first, second);
        assertTrue(encoder.matches("1234567", first));
        assertTrue(encoder.matches("1234567", second));
        assertFalse(encoder.matches("7654321", first));
    }
}
