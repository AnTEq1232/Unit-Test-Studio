package com.unittests.studio.history;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import com.unittests.studio.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.config.ScheduledTaskHolder;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class HistoryRetentionJobTests {

	@Autowired
	private HistoryRetentionJob job;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired(required = false)
	private ScheduledTaskHolder scheduledTasks;

	@Test
	void deletesOnlyRunsOlderThanThirtyDays() {
		insertRun("Expired.java", Duration.ofDays(30).plusMinutes(1));
		insertRun("Kept.java", Duration.ofDays(30).minusMinutes(1));

		job.deleteExpiredRuns();

		assertThat(jdbc.queryForList("SELECT source_name FROM test_runs", String.class)).containsExactly("Kept.java");
	}

	@Test
	void runsOnSchedule() {
		assertThat(scheduledTasks).isNotNull();
		assertThat(scheduledTasks.getScheduledTasks()).anySatisfy(
				task -> assertThat(task.toString()).contains("HistoryRetentionJob.deleteExpiredRuns"));
	}

	private void insertRun(String sourceName, Duration age) {
		jdbc.update("""
				INSERT INTO test_runs (id, browser_id_hash, source_name, framework, source_code,
				                       generated_test_code, model_used, created_at)
				VALUES (?, ?, ?, 'JAVA_JUNIT5', 'class A {}', 'class ATest {}', 'test-model', ?)
				""", UUID.randomUUID(), "a".repeat(64), sourceName,
				Instant.now().minus(age).atOffset(ZoneOffset.UTC));
	}

}
