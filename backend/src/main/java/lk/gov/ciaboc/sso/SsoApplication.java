package lk.gov.ciaboc.sso;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * CIABOC Single Sign-On: one place for accounts, roles and access to every connected application.
 * It is an OpenID Connect provider, an administration API and the web pages, all on one port.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class SsoApplication {

    public static void main(String[] args) {
        SpringApplication.run(SsoApplication.class, args);
    }
}
