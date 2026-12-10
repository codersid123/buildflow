package com.buildflow.worker;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.buildflow.worker.config.RabbitConfig;

@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create",   // empty DB in the container: let Hibernate make the jobs table
        "worker.retry-delay-ms=1000"              // wait 1s between retries instead of 10s
})
@Import(TestcontainersConfig.class)
class RetryDlqIntegrationTest {

    private static final long JOB_ID = 1001L;

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private RabbitTemplate rabbitTemplate;

    @Test
    void alwaysFailingJob_isRetried3Times_thenLandsInDlq() {
        // 1. A job whose command always fails
        jdbcTemplate.update(
                "INSERT INTO jobs (id, command, status, retry_count) VALUES (?, ?, 'PENDING', 0)",
                JOB_ID, "exit 1");

        // 2. Send it to the worker, the same way the API does
        rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, RabbitConfig.JOB_ROUTING_KEY,
                String.valueOf(JOB_ID));

        // 3. Wait (up to 20s) for it to show up in the bin
        Object dead = rabbitTemplate.receiveAndConvert(RabbitConfig.DEAD_LETTER_QUEUE, 20_000);
        assertThat(dead).isEqualTo(String.valueOf(JOB_ID));

        // 4. Database agrees: FAILED, and all 3 retries used
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT status, retry_count FROM jobs WHERE id = ?", JOB_ID);
        assertThat(row.get("status")).isEqualTo("FAILED");
        assertThat(row.get("retry_count")).isEqualTo(3);
    }
}
