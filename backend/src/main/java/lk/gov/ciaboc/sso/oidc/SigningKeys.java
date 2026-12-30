package lk.gov.ciaboc.sso.oidc;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import java.security.GeneralSecurityException;
import java.text.ParseException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lk.gov.ciaboc.sso.web.Times;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * The keys that sign tokens. The first one is made on the first start. Applications fetch the public halves from
 * /oauth2/jwks. The newest key signs; older ones stay published so that tokens already handed out remain valid.
 */
@Component
class SigningKeys {

    private static final Logger log = LoggerFactory.getLogger(SigningKeys.class);

    private final List<JWK> newestFirst;

    SigningKeys(JdbcClient jdbc, SecretBox box, Clock clock) throws JOSEException, GeneralSecurityException {
        List<String> stored = jdbc.sql("SELECT encrypted_key FROM signing_key ORDER BY created_at DESC").query(String.class).list();
        if (stored.isEmpty()) {
            RSAKey key = new RSAKeyGenerator(2048).keyUse(KeyUse.SIGNATURE).algorithm(JWSAlgorithm.RS256)
                    .keyID(UUID.randomUUID().toString()).generate();
            jdbc.sql("INSERT INTO signing_key (id, encrypted_key, created_at) VALUES (:id, :key, :now)")
                    .param("id", key.getKeyID()).param("key", box.lock(key.toJSONString()))
                    .param("now", Times.param(clock.instant())).update();
            log.info("Created the token-signing key {}", key.getKeyID());
            this.newestFirst = List.of(key);
            return;
        }
        List<JWK> keys = new ArrayList<>();
        for (String locked : stored) {
            try {
                keys.add(JWK.parse(box.unlock(locked)));
            } catch (GeneralSecurityException | ParseException ex) {
                throw new IllegalStateException("The token-signing key cannot be read: SSO_SECRET_KEY is not the value "
                        + "this database was set up with. Put the original SSO_SECRET_KEY back.", ex);
            }
        }
        this.newestFirst = List.copyOf(keys);
    }

    JWKSet all() {
        return new JWKSet(newestFirst);
    }

    JWK newest() {
        return newestFirst.getFirst();
    }
}
