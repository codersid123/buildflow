package com.buildflow.worker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.buildflow.worker.config.RabbitConfig;

@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create",
        "worker.retry-delay-ms=1000"              // same settings as the DLQ test -> Spring reuses the same containers
})
@Import(TestcontainersConfig.class)
class HappyPathIntegrationTest {

    private static final long JOB_ID = 2001L;     // different ID from the DLQ test

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private RabbitTemplate rabbitTemplate;

    @Test
    void goodJob_isExecuted_andMarkedSuccess() {
        // 1. A job that will succeed
        jdbcTemplate.update(
                "INSERT INTO jobs (id, command, status, retry_count) VALUES (?, ?, 'PENDING', 0)",
                JOB_ID, "echo hello");

        // 2. Hand it to the worker
        rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, RabbitConfig.JOB_ROUTING_KEY,
                String.valueOf(JOB_ID));

        // 3. Keep checking the DB until it says SUCCESS (max 10s)
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            String status = jdbcTemplate.queryForObject(
                    "SELECT status FROM jobs WHERE id = ?", String.class, JOB_ID);
            assertThat(status).isEqualTo("SUCCESS");
        });

        // 4. Check the details the worker saved
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT exit_code, output, worker_id, retry_count FROM jobs WHERE id = ?", JOB_ID);
        assertThat(row.get("exit_code")).isEqualTo(0);
        assertThat((String) row.get("output")).contains("hello");
        assertThat(row.get("worker_id")).isNotNull();   // the Day 10 claim recorded who ran it
        assertThat(row.get("retry_count")).isEqualTo(0);
    }
}
