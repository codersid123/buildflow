package com.buildflow.worker.heartbeat;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class HeartbeatSender {

    private static final Logger log = LoggerFactory.getLogger(HeartbeatSender.class);

    private final StringRedisTemplate redis;
    private final WorkerIdentity identity;
    private final Duration ttl;

    public HeartbeatSender(StringRedisTemplate redis,
                           WorkerIdentity identity,
                           @Value("${worker.heartbeat-ttl-seconds:30}") long ttlSeconds) {
        this.redis = redis;
        this.identity = identity;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    @Scheduled(fixedRateString = "${worker.heartbeat-interval-ms:10000}")
    public void beat() {
        String key = "worker:" + identity.getId() + ":heartbeat";
        try {
            redis.opsForValue().set(key, Instant.now().toString(), ttl);
        } catch (DataAccessException e) {
            log.warn("Heartbeat failed: {}", e.getMessage());
        }
    }
}
