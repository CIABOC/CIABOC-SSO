package lk.gov.ciaboc.sso.config;

import java.time.Clock;
import java.util.Map;
import org.springframework.boot.web.servlet.ServletContextInitializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
class AppConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Hashes are stored with their method in front ("{bcrypt}..."), so a stronger method can be added later. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new DelegatingPasswordEncoder("bcrypt", Map.of("bcrypt", new BCryptPasswordEncoder(12)));
    }

    @Bean
    ServletContextInitializer secureSessionCookie(SsoProperties properties) {
        return servletContext -> servletContext.getSessionCookieConfig().setSecure(properties.https());
    }
}
