package lk.gov.ciaboc.sso.oidc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.GeneralSecurityException;
import java.time.Duration;
import java.time.ZoneOffset;
import lk.gov.ciaboc.sso.config.SsoProperties;
import org.junit.jupiter.api.Test;

class SecretBoxTest {

    private static SecretBox box(String key) throws GeneralSecurityException {
        return new SecretBox(new SsoProperties("http://localhost:9000", key, ZoneOffset.UTC, Duration.ofHours(1),
                new SsoProperties.SignIn(5, Duration.ofMinutes(15), 50), null, null));
    }

    @Test
    void onlyTheSameKeyOpensTheBox() throws GeneralSecurityException {
        String locked = box("one-secret-key-with-more-than-32-characters").lock("private key");
        assertThat(locked).doesNotContain("private");
        assertThat(box("one-secret-key-with-more-than-32-characters").unlock(locked)).isEqualTo("private key");
        assertThatThrownBy(() -> box("another-secret-key-with-32-characters-too").unlock(locked)).isInstanceOf(GeneralSecurityException.class);
    }
}
