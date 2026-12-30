package com.taha.roleaccess;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

@Configuration
class SecurityConfig {

    @Bean
    SecurityFilterChain security(HttpSecurity http, SecurityContextRepository sessions) throws Exception {
        return http
                .authorizeHttpRequests(rules -> rules
                        .requestMatchers("/api/login").permitAll()
                        .requestMatchers("/api/**").authenticated()     // every other API call needs a login
                        .anyRequest().permitAll())                      // the React files themselves are public
                .csrf(csrf -> csrf.spa())       // changes need a token that other websites cannot read
                .securityContext(context -> context.securityContextRepository(sessions))
                .logout(logout -> logout.logoutUrl("/api/logout")
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .build();
    }

    /** BCrypt is a slow one-way hash with a random salt. The real password is never stored. */
    @Bean
    PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityContextRepository sessions() {
        return new HttpSessionSecurityContextRepository();
    }

    /** We log in with LoginService. This empty one stops Spring from creating its own default user. */
    @Bean
    UserDetailsService noSpringUsers() {
        return username -> {
            throw new UsernameNotFoundException("Not used");
        };
    }
}
