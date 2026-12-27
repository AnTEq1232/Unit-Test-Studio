package com.unittests.studio.history;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Removes old history. Runs at startup and then hourly, because the application is not always on. */
@Component
class HistoryRetentionJob {

	private static final Duration RETENTION = Duration.ofDays(30);

	private final TestRunRepository runs;

	HistoryRetentionJob(TestRunRepository runs) {
		this.runs = runs;
	}

	@Scheduled(fixedRate = 1, timeUnit = TimeUnit.HOURS)
	@Transactional
	void deleteExpiredRuns() {
		runs.deleteCreatedBefore(Instant.now().minus(RETENTION));
	}

}
