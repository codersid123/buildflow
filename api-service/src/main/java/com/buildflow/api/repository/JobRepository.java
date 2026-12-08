package com.buildflow.api.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.buildflow.api.model.Job;
import com.buildflow.api.model.JobStatus;

public interface JobRepository extends JpaRepository<Job, Long> {

    List<Job> findByStatus(JobStatus status);

    List<Job> findByOwnerUsernameOrderByCreatedAtDesc(String username);

    Optional<Job> findByIdAndOwnerUsername(Long id, String username);

    @Override
    @EntityGraph(attributePaths = "owner")
    List<Job> findAll();

    /** Dead worker's job: RUNNING -> PENDING, only if still RUNNING. Returns 1 if reset. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("""
            UPDATE Job j
               SET j.status = :pending, j.workerId = null, j.updatedAt = :now
             WHERE j.id = :id AND j.status = :running
            """)
    int requeue(@Param("id") Long id,
                @Param("running") JobStatus running,
                @Param("pending") JobStatus pending,
                @Param("now") Instant now);
}
