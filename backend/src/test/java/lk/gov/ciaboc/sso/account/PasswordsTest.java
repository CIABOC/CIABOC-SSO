package lk.gov.ciaboc.sso.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class PasswordsTest {

    private final Passwords passwords = new Passwords(new BCryptPasswordEncoder(4));

    @Test
    void refusesWeakPasswords() {
        assertThat(passwords.problemWith("short-1", "nimal")).contains("at least 10");
        assertThat(passwords.problemWith("only-letters-here", "nimal")).contains("number");
        assertThat(passwords.problemWith("1234509876", "nimal")).contains("letter");
        assertThat(passwords.problemWith("NIMAL-is-great-1", "nimal")).contains("username");
        assertThat(passwords.problemWith("Password-2026", "nimal")).contains("easy to guess");
        assertThat(passwords.problemWith("a1".repeat(37), "nimal")).contains("at most 72");
        // 24 Sinhala letters are 72 bytes, so one digit more is too long for BCrypt
        assertThat(passwords.problemWith("ක".repeat(24) + "1", "nimal")).contains("at most 72");
    }

    @Test
    void acceptsAReasonablePassword() {
        assertThat(passwords.problemWith("green-river-42", "nimal")).isNull();
        assertThat(passwords.problemWith("පරිශීලක2026", "nimal")).isNull();
    }

    @Test
    void temporaryPasswordsFollowTheRulesAndNeverRepeat() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            String password = passwords.newTemporaryPassword();
            assertThat(passwords.problemWith(password, "nimal")).isNull();
            assertThat(seen.add(password)).isTrue();
        }
    }
}
