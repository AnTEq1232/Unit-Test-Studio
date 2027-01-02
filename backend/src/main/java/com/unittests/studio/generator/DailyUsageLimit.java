package com.unittests.studio.generator;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import com.unittests.studio.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

/**
 * Counts generations per day in the database, so neither a restart nor deleting the history resets
 * the limit. A day starts at midnight Pacific time, when Google renews its own daily quota.
 * A limit of 0 turns it off, and then nothing is counted.
 */
@Component
public class DailyUsageLimit {

	private static final ZoneId QUOTA_ZONE = ZoneId.of("America/Los_Angeles");

	private final JdbcClient jdbc;

	private final Clock clock;

	private final int perDay;

	DailyUsageLimit(JdbcClient jdbc, Clock clock, @Value("${studio.generation.per-day}") int perDay) {
		Assert.isTrue(perDay >= 0, "The daily generation limit cannot be negative");
		this.jdbc = jdbc;
		this.clock = clock;
		this.perDay = perDay;
	}

	/**
	 * Uses one generation or fails with 429. Checking and increasing the counter is one SQL
	 * statement, so simultaneous requests cannot exceed the limit.
	 */
	public void use() {
		if (perDay == 0) {
			return;
		}
		ZonedDateTime now = clock.instant().atZone(QUOTA_ZONE);
		LocalDate today = now.toLocalDate();
		int updated = jdbc.sql("""
				INSERT INTO daily_usage AS usage (usage_date, request_count) VALUES (:today, 1)
				ON CONFLICT (usage_date) DO UPDATE SET request_count = usage.request_count + 1
				WHERE usage.request_count < :perDay
				""").param("today", today).param("perDay", perDay).update();
		if (updated == 0) {
			Duration wait = Duration.between(now, today.plusDays(1).atStartOfDay(QUOTA_ZONE));
			throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "The daily limit of " + perDay
					+ " generations has been used up. Try again in " + describe(wait) + ".");
		}
	}

	/** Rounded up, so that trying again after this time works. */
	private static String describe(Duration wait) {
		long minutes = wait.plusSeconds(59).toMinutes();
		if (minutes < 60) {
			return minutes + (minutes == 1 ? " minute" : " minutes");
		}
		long hours = (minutes + 59) / 60;
		return hours + (hours == 1 ? " hour" : " hours");
	}

}
