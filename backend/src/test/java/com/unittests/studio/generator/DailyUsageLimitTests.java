package com.unittests.studio.generator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNoException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.unittests.studio.TestcontainersConfiguration;
import com.unittests.studio.common.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class DailyUsageLimitTests {

	/** 23:30 on 9 January in California, which is already 10 January in Poland. */
	private static final Instant HALF_AN_HOUR_BEFORE_RESET = Instant.parse("2027-01-10T07:30:00Z");

	@Autowired
	private JdbcClient jdbc;

	@BeforeEach
	void clearUsage() {
		jdbc.sql("DELETE FROM daily_usage").update();
	}

	@Test
	void rejectsRequestsOverTheLimitAndSaysWhenToTryAgain() {
		DailyUsageLimit limit = limit(2, HALF_AN_HOUR_BEFORE_RESET);
		limit.use();
		limit.use();

		assertThatExceptionOfType(ApiException.class).isThrownBy(limit::use).satisfies(ex -> {
			assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
			assertThat(ex.getMessage()).contains("daily limit of 2", "in 30 minutes");
		});
		assertThat(jdbc.sql("SELECT request_count FROM daily_usage").query(Integer.class).single()).isEqualTo(2);
	}

	@Test
	void longWaitIsGivenInHours() {
		DailyUsageLimit limit = limit(1, HALF_AN_HOUR_BEFORE_RESET.minusSeconds(5 * 3_600));
		limit.use();

		assertThatExceptionOfType(ApiException.class).isThrownBy(limit::use).withMessageContaining("in 6 hours");
	}

	@Test
	void startsAgainAtMidnightPacificTime() {
		limit(1, HALF_AN_HOUR_BEFORE_RESET).use();

		limit(1, HALF_AN_HOUR_BEFORE_RESET.plusSeconds(1_800)).use();

		assertThat(jdbc.sql("SELECT usage_date::text FROM daily_usage ORDER BY 1").query(String.class).list())
			.containsExactly("2027-01-09", "2027-01-10");
	}

	@Test
	void simultaneousRequestsCannotExceedTheLimit() throws Exception {
		DailyUsageLimit limit = limit(5, HALF_AN_HOUR_BEFORE_RESET);
		Callable<Boolean> attempt = () -> {
			try {
				limit.use();
				return true;
			}
			catch (ApiException ex) {
				return false;
			}
		};
		int accepted = 0;
		try (ExecutorService threads = Executors.newFixedThreadPool(8)) {
			for (Future<Boolean> result : threads.invokeAll(List.of(attempt, attempt, attempt, attempt, attempt,
					attempt, attempt, attempt, attempt, attempt))) {
				accepted += result.get() ? 1 : 0;
			}
		}

		assertThat(accepted).isEqualTo(5);
	}

	@Test
	void zeroTurnsTheLimitOff() {
		DailyUsageLimit limit = limit(0, HALF_AN_HOUR_BEFORE_RESET);

		assertThatNoException().isThrownBy(limit::use);
	}

	@Test
	void limitCannotBeNegative() {
		assertThatIllegalArgumentException().isThrownBy(() -> limit(-1, HALF_AN_HOUR_BEFORE_RESET));
	}

	private DailyUsageLimit limit(int perDay, Instant now) {
		return new DailyUsageLimit(jdbc, Clock.fixed(now, ZoneOffset.UTC), perDay);
	}

}
