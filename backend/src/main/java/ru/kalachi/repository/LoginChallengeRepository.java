package ru.kalachi.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import ru.kalachi.model.auth.LoginChallenge;

import java.time.Instant;
import java.util.Optional;

public interface LoginChallengeRepository extends CrudRepository<LoginChallenge, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select challenge from LoginChallenge challenge where challenge.phone = :phone")
    Optional<LoginChallenge> findByPhoneForUpdate(@Param("phone") String phone);

    @Modifying
    @Query(value = """
        insert into login_challenges (phone, verifier, session_key, expires_at, used)
        values (:phone, :verifier, :sessionKey, :expiresAt, false)
        on conflict (phone) do update set verifier = excluded.verifier, session_key = excluded.session_key,
            expires_at = excluded.expires_at, used = false
        """, nativeQuery = true)
    void replace(@Param("phone") String phone, @Param("verifier") String verifier,
                 @Param("sessionKey") String sessionKey, @Param("expiresAt") Instant expiresAt);

    @Modifying
    @Query("delete from LoginChallenge where expiresAt < :cutoff")
    void deleteExpired(@Param("cutoff") Instant cutoff);
}
