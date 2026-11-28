package edu.css3008.purchase.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

/**
 * Users and password checks. Passwords are stored only as BCrypt hashes.
 */
@Configuration
public class AccountConfiguration {
    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /** Two classroom users that exist only on the dev profile (the laptop). */
    @Bean
    @Profile("dev")
    public UserDetailsService devUsers(PasswordEncoder encoder) {
        return new InMemoryUserDetailsManager(
                User.withUsername("aliya")
                        .password(encoder.encode("requester-dev"))
                        .roles(SecurityConfiguration.REQUESTER)
                        .build(),
                User.withUsername("timur")
                        .password(encoder.encode("approver-dev"))
                        .roles(SecurityConfiguration.APPROVER)
                        .build());
    }

    /** Other profiles ship no dev users, so every login there is 401. */
    @Bean
    @Profile("!dev")
    public UserDetailsService noUsers() {
        return new InMemoryUserDetailsManager();
    }

    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService users, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(users);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }
}
