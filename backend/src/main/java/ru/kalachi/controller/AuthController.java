package ru.kalachi.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ru.kalachi.config.SecurityConfig;
import ru.kalachi.model.auth.Identity;
import ru.kalachi.model.auth.dto.CodeRequest;
import ru.kalachi.model.auth.dto.CodeResponse;
import ru.kalachi.model.auth.dto.StaffLoginRequest;
import ru.kalachi.model.auth.dto.VerifyCodeRequest;
import ru.kalachi.model.error.ApiException;
import ru.kalachi.service.AuthService;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    private final HttpSessionSecurityContextRepository sessions;

    AuthController(AuthService auth, HttpSessionSecurityContextRepository sessions) {
        this.auth = auth;
        this.sessions = sessions;
    }

    @GetMapping("/csrf")
    ResponseEntity<CsrfToken> csrf(CsrfToken token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(token);
    }

    @GetMapping("/me")
    Identity me(@AuthenticationPrincipal Identity identity) {
        if (identity == null) {
            throw ApiException.unauthenticated("Войдите в аккаунт");
        }
        return identity;
    }

    @PostMapping("/code")
    ResponseEntity<CodeResponse> code(@RequestBody CodeRequest input, HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(auth.issue(input.phone(), request.getSession().getId()));
    }

    @PostMapping("/verify")
    Identity verify(@RequestBody VerifyCodeRequest input, HttpServletRequest request, HttpServletResponse response) {
        Identity identity = auth.verify(input, request.getSession().getId());
        SecurityConfig.signIn(identity, request, response, sessions);
        return identity;
    }

    @PostMapping("/staff")
    Identity staff(@RequestBody StaffLoginRequest input, HttpServletRequest request, HttpServletResponse response) {
        Identity identity = auth.staff(input);
        SecurityConfig.signIn(identity, request, response, sessions);
        return identity;
    }
}
