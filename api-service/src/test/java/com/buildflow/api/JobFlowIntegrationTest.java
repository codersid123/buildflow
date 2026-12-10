package com.buildflow.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.buildflow.api.config.RabbitConfig;
import com.buildflow.api.dto.CreateJobRequest;
import com.buildflow.api.dto.JobResponse;
import com.buildflow.api.model.Job;
import com.buildflow.api.model.JobStatus;
import com.buildflow.api.model.Role;
import com.buildflow.api.model.User;
import com.buildflow.api.repository.JobRepository;
import com.buildflow.api.repository.UserRepository;
import com.buildflow.api.service.JobService;

@SpringBootTest
@Import(TestcontainersConfig.class)
class JobFlowIntegrationTest {

    @Autowired private JobService jobService;
    @Autowired private JobRepository jobRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RabbitTemplate rabbitTemplate;
    @Autowired private AmqpAdmin amqpAdmin;

    private String username;

    @BeforeEach
    void setUp() {
        amqpAdmin.purgeQueue(RabbitConfig.QUEUE, false);          // start with an empty rail
        username = "alice-" + System.nanoTime();                  // unique name every run
        userRepository.save(new User(username, "not-a-real-hash", Role.USER));
    }

    @Test
    void createJob_savesToDatabase_andPublishesToQueue() {
        // 1. Act: create a job like the controller would
        JobResponse created = jobService.createJob(
                new CreateJobRequest("https://github.com/x/y", "main", "echo hello"), username);

        // 2. Order book: is it in Postgres as PENDING?
        Job saved = jobRepository.findById(created.id()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(JobStatus.PENDING);
        assertThat(saved.getCommand()).isEqualTo("echo hello");

        // 3. Kitchen rail: did a message with this job's ID reach job.queue?
        Object message = rabbitTemplate.receiveAndConvert(RabbitConfig.QUEUE, 5000);  // wait up to 5s
        assertThat(message).isEqualTo(created.id().toString());
    }
}
