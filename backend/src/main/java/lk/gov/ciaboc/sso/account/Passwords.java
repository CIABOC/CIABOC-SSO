package lk.gov.ciaboc.sso.account;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Password rules, hashing, and the temporary passwords given to new accounts. */
@Component
public class Passwords {

    public static final int MIN_LENGTH = 10;
    /** BCrypt reads only the first 72 bytes, so anything longer would give a false sense of security. */
    private static final int MAX_BYTES = 72;
    private static final List<String> TOO_COMMON = List.of("password", "qwerty", "ciaboc", "12345678", "abc123");

    /** Without look-alikes (0/O, 1/l/I), because temporary passwords are read out or written down. */
    private static final String TEMPORARY_ALPHABET = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final PasswordEncoder encoder;
    private final SecureRandom random = new SecureRandom();
    private final String hashOfNothing;

    Passwords(PasswordEncoder encoder) {
        this.encoder = encoder;
        this.hashOfNothing = encoder.encode(newTemporaryPassword());
    }

    public String hash(String password) {
        return encoder.encode(password);
    }

    public boolean matches(String password, String hash) {
        return encoder.matches(password, hash);
    }

    /** Takes as long as a real check, so the answering time does not reveal whether a username exists. */
    public void checkAgainstNothing(String password) {
        encoder.matches(password, hashOfNothing);
    }

    /** What is wrong with a new password, or null when it is acceptable. */
    public String problemWith(String password, String username) {
        String lower = password.toLowerCase(Locale.ROOT);
        if (password.length() < MIN_LENGTH) {
            return "Use at least " + MIN_LENGTH + " characters";
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return "Use at most " + MAX_BYTES + " characters";
        }
        if (password.chars().noneMatch(Character::isLetter) || password.chars().noneMatch(Character::isDigit)) {
            return "Include at least one letter and one number";
        }
        if (lower.contains(username.toLowerCase(Locale.ROOT))) {
            return "Do not use the username in the password";
        }
        if (TOO_COMMON.stream().anyMatch(lower::contains)) {
            return "This password is too easy to guess";
        }
        return null;
    }

    /** For example "Kx7m-Pq2v-Rt9w": easy to pass on, hard to guess, and replaced at the first sign-in. */
    public String newTemporaryPassword() {
        while (true) {
            StringBuilder password = new StringBuilder();
            for (int i = 0; i < 12; i++) {
                if (i > 0 && i % 4 == 0) {
                    password.append('-');
                }
                password.append(TEMPORARY_ALPHABET.charAt(random.nextInt(TEMPORARY_ALPHABET.length())));
            }
            if (password.chars().anyMatch(Character::isDigit) && password.chars().anyMatch(Character::isLetter)) {
                return password.toString();
            }
        }
    }
}
