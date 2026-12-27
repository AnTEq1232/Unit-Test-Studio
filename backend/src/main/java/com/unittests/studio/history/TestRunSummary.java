package com.unittests.studio.history;

import java.time.Instant;
import java.util.UUID;

/** One line of the history list, without any code. */
record TestRunSummary(UUID id, String sourceName, String sourceUrl, Framework framework, Instant createdAt) {
}
