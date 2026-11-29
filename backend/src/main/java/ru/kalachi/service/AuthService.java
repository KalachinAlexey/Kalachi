package ru.kalachi.service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.kalachi.model.auth.Identity;
import ru.kalachi.model.auth.LoginChallenge;
import ru.kalachi.model.auth.dto.CodeResponse;
import ru.kalachi.model.auth.dto.StaffLoginRequest;
import ru.kalachi.model.auth.dto.VerifyCodeRequest;
import ru.kalachi.model.customer.Customer;
import ru.kalachi.model.error.ApiException;
import ru.kalachi.model.loyalty.Tier;
import ru.kalachi.repository.CustomerRepository;
import ru.kalachi.repository.LoginChallengeRepository;
import ru.kalachi.repository.StoreRepository;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {
    private final CustomerRepository customers;
    private final StoreRepository stores;
    private final LoginChallengeRepository challenges;
    private final Clock clock;
    private final PasswordEncoder passwords;
    private final SecureRandom random = new SecureRandom();
    private final byte[] codeKey = random.generateSeed(32);
    private final String dummyHash;
    private final String baristaHash;
    private final String adminHash;
    private final UUID storeId;

    AuthService(CustomerRepository customers, StoreRepository stores, LoginChallengeRepository challenges,
                Clock clock, PasswordEncoder passwords,
                @Value("${kalachi.barista-password}") String baristaPassword,
                @Value("${kalachi.admin-password}") String adminPassword,
                @Value("${kalachi.store-id}") UUID storeId) {
        this.customers = customers;
        this.stores = stores;
        this.challenges = challenges;
        this.clock = clock;
        this.passwords = passwords;
        dummyHash = passwords.encode(UUID.randomUUID().toString());
        baristaHash = baristaPassword.isBlank() ? null : passwords.encode(baristaPassword);
        adminHash = adminPassword.isBlank() ? null : passwords.encode(adminPassword);
        this.storeId = storeId;
    }

    @Transactional
    public CodeResponse issue(String rawPhone, String session) {
        String phone = InputValidation.phone(rawPhone);
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        Instant expiresAt = clock.instant().plusSeconds(300);
        challenges.replace(phone, verifier(phone, session, code), Digests.sha256(session), expiresAt);
        return new CodeResponse(code, expiresAt, !customers.existsByPhone(phone));
    }

    @Transactional
    public Identity verify(VerifyCodeRequest input, String session) {
        String phone = InputValidation.phone(input.phone());
        LoginChallenge challenge = challenges.findByPhoneForUpdate(phone).orElse(null);
        Instant now = clock.instant();
        if (challenge == null || challenge.isUsed() || !now.isBefore(challenge.getExpiresAt())
            || !Digests.sha256(session).equals(challenge.getSessionKey())) {
            throw ApiException.invalid("Запросите новый код");
        }
        String code = input.code();
        if (code == null || !code.matches("[0-9]{6}") || !MessageDigest.isEqual(
            challenge.getVerifier().getBytes(StandardCharsets.US_ASCII),
            verifier(phone, session, code).getBytes(StandardCharsets.US_ASCII))) {
            throw ApiException.invalid("Неверный код");
        }

        Customer customer = customers.findByPhone(phone).orElse(null);
        if (customer == null) {
            customer = register(phone, input.name(), now);
        }
        if (!customer.isActive()) {
            throw ApiException.forbidden("Аккаунт недоступен");
        }
        challenge.setUsed(true);
        return new Identity(customer.getId(), null, "CUSTOMER");
    }

    @Transactional(readOnly = true)
    public Identity staff(StaffLoginRequest input) {
        String login = InputValidation.label(input.login(), "Введите логин").toLowerCase(Locale.ROOT);
        if (input.password() == null || input.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.unauthenticated("Неверный логин или пароль");
        }
        String hash = switch (login) {
            case "barista" -> baristaHash;
            case "admin" -> adminHash;
            default -> null;
        };
        boolean correct = passwords.matches(input.password(), hash == null ? dummyHash : hash);
        if (!correct || hash == null || !stores.existsById(storeId)) {
            throw ApiException.unauthenticated("Неверный логин или пароль");
        }
        return new Identity(null, storeId, "admin".equals(login) ? "ADMIN" : "BARISTA");
    }

    private Customer register(String phone, String name, Instant now) {
        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setPhone(phone);
        customer.setDisplayName(InputValidation.label(name, "Укажите имя или псевдоним"));
        customer.setCreatedAt(now);
        customer.setActive(true);
        customer.setLoyaltyTier(Tier.BRONZE);
        customers.insert(customer);
        return customer;
    }

    private String verifier(String phone, String session, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(codeKey, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((phone + ":" + session + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
