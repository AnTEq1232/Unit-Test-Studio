package com.unittests.studio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class SchemaMigrationTests {

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void deletingRunAlsoDeletesItsEdgeCases() {
		UUID runId = insertRun("JAVA_JUNIT5");
		jdbc.update("INSERT INTO edge_cases (id, test_run_id, title, category, description) VALUES (?, ?, ?, ?, ?)",
				UUID.randomUUID(), runId, "Null input", "NULL_CHECK", "Passes null");
		assertThat(countEdgeCases(runId)).isEqualTo(1);

		jdbc.update("DELETE FROM test_runs WHERE id = ?", runId);

		assertThat(countEdgeCases(runId)).isZero();
	}

	@Test
	void rejectsUnknownFramework() {
		assertThatThrownBy(() -> insertRun("PYTHON_PYTEST")).isInstanceOf(DataIntegrityViolationException.class);
	}

	/** PostgreSQL normally repeats the rejected row in the error, which would put user code in the logs. */
	@Test
	void databaseErrorDoesNotContainUserCode() {
		assertThatThrownBy(() -> insertRun("PYTHON_PYTEST"))
			.satisfies(ex -> assertThat(ex.getMessage()).doesNotContain("class Calculator"));
	}

	private UUID insertRun(String framework) {
		UUID id = UUID.randomUUID();
		jdbc.update("""
				INSERT INTO test_runs (id, browser_id_hash, source_name, framework, source_code,
				                       generated_test_code, model_used, created_at)
				VALUES (?, ?, ?, ?, ?, ?, ?, now())
				""", id, "a".repeat(64), "Calculator.java", framework, "class Calculator {}", "class CalculatorTest {}",
				"test-model");
		return id;
	}

	private int countEdgeCases(UUID runId) {
		return jdbc.queryForObject("SELECT count(*) FROM edge_cases WHERE test_run_id = ?", Integer.class, runId);
	}

}
