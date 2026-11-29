package ru.kalachi.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.kalachi.repository.LoginChallengeRepository;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

@Service
class MaintenanceService {
    private final LoginChallengeRepository challenges;
    private final Clock clock;

    MaintenanceService(LoginChallengeRepository challenges, Clock clock) {
        this.challenges = challenges;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 3_600_000)
    @Transactional
    void expire() {
        var cutoff = clock.instant().minus(1, ChronoUnit.DAYS);
        challenges.deleteExpired(cutoff);
    }
}
