package com.tracebox.inventory.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/** Hourly purge of revoked-token rows whose JWT has expired anyway (keeps the table small). */
@Component
public class RevokedTokenCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(RevokedTokenCleanupJob.class);

    private final RevokedTokenRepository repository;

    public RevokedTokenCleanupJob(RevokedTokenRepository repository) {
        this.repository = repository;
    }

    @Scheduled(cron = "0 15 * * * *")
    @Transactional
    public void purgeExpired() {
        int removed = repository.deleteExpired(Instant.now());
        log.debug("Purged {} expired revoked tokens", removed);
    }
}
