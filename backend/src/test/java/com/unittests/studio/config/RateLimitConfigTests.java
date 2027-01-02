package com.unittests.studio.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.bucket4j.Bucket;
import org.junit.jupiter.api.Test;

class RateLimitConfigTests {

	private final RateLimitConfig config = new RateLimitConfig();

	@Test
	void allowsOnlyTheGivenNumberOfGenerations() {
		Bucket bucket = config.generationBucket(5);

		assertThat(bucket.tryConsume(5)).isTrue();
		assertThat(bucket.tryConsume(1)).isFalse();
	}

	@Test
	void zeroTurnsTheGenerationLimitOff() {
		assertThat(config.generationBucket(0).tryConsume(1_000_000)).isTrue();
	}

	@Test
	void generationLimitCannotBeNegative() {
		assertThatIllegalArgumentException().isThrownBy(() -> config.generationBucket(-1));
	}

}
