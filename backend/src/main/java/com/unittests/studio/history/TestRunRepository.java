package com.unittests.studio.history;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * Extends the empty {@link Repository} on purpose: there is no findById or deleteById that could
 * be called without the browser hash.
 */
interface TestRunRepository extends Repository<TestRun, UUID> {

	TestRun save(TestRun run);

	/** Selects only the listed columns, so the code is not even read from the database. */
	@Query("""
			SELECT new com.unittests.studio.history.TestRunSummary(
			    r.id, r.sourceName, r.sourceUrl, r.framework, r.createdAt)
			FROM TestRun r
			WHERE r.browserIdHash = :browserIdHash
			ORDER BY r.createdAt DESC
			""")
	List<TestRunSummary> findSummaries(String browserIdHash, Limit limit);

	@Query("SELECT r FROM TestRun r LEFT JOIN FETCH r.edgeCases WHERE r.id = :id AND r.browserIdHash = :browserIdHash")
	Optional<TestRun> findOwned(UUID id, String browserIdHash);

	/** Returns 1 only for the first result of a run, so two requests at once cannot save it twice. */
	@Modifying(clearAutomatically = true)
	@Query("""
			UPDATE TestRun r SET r.executionStatus = :status, r.executionDetail = :detail
			WHERE r.id = :id AND r.browserIdHash = :browserIdHash AND r.executionStatus IS NULL
			""")
	int markExecuted(UUID id, String browserIdHash, ExecutionStatus status, String detail);

	/** Returns 1 only for the first attempt, so a run is never repaired twice. */
	@Modifying(clearAutomatically = true)
	@Query("""
			UPDATE TestRun r SET r.repairStatus = STARTED
			WHERE r.id = :id AND r.browserIdHash = :browserIdHash AND r.repairStatus IS NULL
			""")
	int startRepair(UUID id, String browserIdHash);

	@Modifying(clearAutomatically = true)
	@Query("""
			UPDATE TestRun r SET r.repairStatus = FAILED
			WHERE r.id = :id AND r.browserIdHash = :browserIdHash AND r.repairStatus = STARTED
			""")
	int failRepair(UUID id, String browserIdHash);

	/** Replaces the tests. The old explanations and results have to be deleted separately. */
	@Modifying(clearAutomatically = true)
	@Query("""
			UPDATE TestRun r SET r.repairStatus = REPAIRED, r.generatedTestCode = :testCode,
			    r.tokensUsed = coalesce(r.tokensUsed + :tokensUsed, r.tokensUsed, :tokensUsed),
			    r.executionStatus = :status, r.executionDetail = :detail
			WHERE r.id = :id AND r.browserIdHash = :browserIdHash AND r.repairStatus = STARTED
			""")
	int finishRepair(UUID id, String browserIdHash, String testCode, Integer tokensUsed, ExecutionStatus status,
			String detail);

	@Modifying
	@Query(value = "DELETE FROM edge_cases WHERE test_run_id = :id", nativeQuery = true)
	void deleteEdgeCases(UUID id);

	@Modifying
	@Query(value = "DELETE FROM test_results WHERE test_run_id = :id", nativeQuery = true)
	void deleteTestResults(UUID id);

	void flush();

	/** Returns the number of deleted runs. The database removes what belongs to them (ON DELETE CASCADE). */
	@Modifying
	@Query("DELETE FROM TestRun r WHERE r.id = :id AND r.browserIdHash = :browserIdHash")
	int deleteOwned(UUID id, String browserIdHash);

	@Modifying
	@Query("DELETE FROM TestRun r WHERE r.createdAt < :cutoff")
	int deleteCreatedBefore(Instant cutoff);

}
