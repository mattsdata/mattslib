package com.mattslib.accounts;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Option B: a small, self-hosted account service built only from Spring parts.
 *
 * <p>It is an OpenID Connect provider: apps send the user here to sign up or sign in, and get
 * back a signed token. Each app is registered in {@code application.yml} with the extra profile
 * fields it needs, so one account works across all apps while each app asks only for its own
 * details.
 */
@SpringBootApplication
@EnableConfigurationProperties(AppsProperties.class)
public class AccountServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AccountServiceApplication.class, args);
    }
}
