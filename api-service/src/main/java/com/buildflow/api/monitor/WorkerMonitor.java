package com.buildflow.api.monitor;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.buildflow.api.messaging.JobPublisher;
import com.buildflow.api.model.Job;
import com.buildflow.api.model.JobStatus;
import com.buildflow.api.repository.JobRepository;

@Component
public class WorkerMonitor {

    private static final Logger log = LoggerFactory.getLogger(WorkerMonitor.class);

    private final JobRepository jobRepository;
    private final StringRedisTemplate redis;
    private final JobPublisher jobPublisher;

    public WorkerMonitor(JobRepository jobRepository, StringRedisTemplate redis, JobPublisher jobPublisher) {
        this.jobRepository = jobRepository;
        this.redis = redis;
        this.jobPublisher = jobPublisher;
    }

    @Scheduled(fixedRateString = "${monitor.check-interval-ms:30000}",
               initialDelayString = "${monitor.check-interval-ms:30000}")
    public void recoverJobsFromDeadWorkers() {
        List<Job> running = jobRepository.findByStatus(JobStatus.RUNNING);
        if (running.isEmpty()) {
            return;
        }

        Map<String, Boolean> aliveCache = new HashMap<>();   // check each worker only once per round

        for (Job job : running) {
            String workerId = job.getWorkerId();
            boolean alive;

            if (workerId == null) {
                alive = false;   // old job from before Day 10: no owner recorded
            } else {
                try {
                    alive = aliveCache.computeIfAbsent(workerId,
                            id -> Boolean.TRUE.equals(redis.hasKey("worker:" + id + ":heartbeat")));
                } catch (DataAccessException e) {
                    // Redis down: we can't tell dead from unknown, so do nothing this round
                    log.warn("Redis unavailable, skipping dead-worker check: {}", e.getMessage());
                    return;
                }
            }

            if (!alive) {
                int reset = jobRepository.requeue(job.getId(), JobStatus.RUNNING, JobStatus.PENDING, Instant.now());
                if (reset == 1) {
                    jobPublisher.publish(job.getId());
                    log.warn("Worker {} is dead, re-queued job {}", workerId, job.getId());
                }
            }
        }
    }
}
