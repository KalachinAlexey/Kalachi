package ru.kalachi.model.auth;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "login_challenges")
public class LoginChallenge {
    @Id
    private String phone;
    private String verifier;
    private String sessionKey;
    private Instant expiresAt;
    private boolean used;

    public String getPhone() {
        return phone;
    }

    public String getVerifier() {
        return verifier;
    }

    public String getSessionKey() {
        return sessionKey;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public boolean isUsed() {
        return used;
    }

    public void setUsed(boolean used) {
        this.used = used;
    }
}
