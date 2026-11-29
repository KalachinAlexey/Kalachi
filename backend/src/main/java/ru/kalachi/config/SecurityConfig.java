package ru.kalachi.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

import ru.kalachi.model.auth.Identity;

import java.util.List;

@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder passwords() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean HttpSessionSecurityContextRepository sessions() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean SecurityFilterChain security(HttpSecurity http, HttpSessionSecurityContextRepository sessions) throws Exception {
        return http
            .securityContext(context -> context.securityContextRepository(sessions))
            .csrf(csrf -> csrf.csrfTokenRepository(new HttpSessionCsrfTokenRepository()))
            .exceptionHandling(errors -> errors.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .authorizeHttpRequests(routes -> routes
                .requestMatchers("/api/customer/**").hasRole("CUSTOMER")
                .requestMatchers("/api/staff/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/staff/**").hasAnyRole("ADMIN", "BARISTA")
                .requestMatchers("/api/auth/**", "/actuator/health", "/", "/index.html", "/assets/**",
                    "/login", "/card", "/history", "/favorite", "/barista", "/barista/login",
                    "/barista/queue", "/barista/menu", "/barista/customers", "/error").permitAll()
                .anyRequest().denyAll())
            .logout(logout -> logout.logoutUrl("/api/auth/logout")
                .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)))
            .build();
    }

    public static void signIn(Identity identity, HttpServletRequest request, HttpServletResponse response,
                       HttpSessionSecurityContextRepository sessions) {
        request.getSession();
        request.changeSessionId();
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(identity, null,
            List.of(new SimpleGrantedAuthority("ROLE_" + identity.role()))));
        SecurityContextHolder.setContext(context);
        sessions.saveContext(context, request, response);
    }
}
