package com.unittests.studio.history;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "test_runs")
class TestRun {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(length = 64)
	private String browserIdHash;

	private String sourceName;

	private String sourceUrl;

	@Enumerated(EnumType.STRING)
	private Framework framework;

	private String sourceCode;

	@OneToMany(cascade = CascadeType.PERSIST)
	@JoinColumn(name = "test_run_id", nullable = false, updatable = false)
	private List<OtherFile> otherFiles = new ArrayList<>();

	private String generatedTestCode;

	private String modelUsed;

	private Integer tokensUsed;

	private Instant createdAt;

	@OneToMany(cascade = CascadeType.PERSIST)
	@JoinColumn(name = "test_run_id", nullable = false, updatable = false)
	private List<EdgeCase> edgeCases = new ArrayList<>();

	/** Null until the tests are run. Set by {@link TestRunRepository#markExecuted}. */
	@Enumerated(EnumType.STRING)
	private ExecutionStatus executionStatus;

	private String executionDetail;

	/** Null when the tests did not need a repair or nobody has tried it. */
	@Enumerated(EnumType.STRING)
	private RepairStatus repairStatus;

	@OneToMany(cascade = CascadeType.PERSIST)
	@JoinColumn(name = "test_run_id", nullable = false, updatable = false)
	private List<TestResult> testResults = new ArrayList<>();

	protected TestRun() {
	}

	TestRun(NewTestRun run) {
		this.browserIdHash = run.browserIdHash();
		this.sourceName = run.sourceName();
		this.sourceUrl = run.sourceUrl();
		this.framework = run.framework();
		this.sourceCode = run.sourceCode();
		run.otherFiles().forEach(file -> this.otherFiles.add(new OtherFile(file)));
		this.generatedTestCode = run.generatedTestCode();
		this.modelUsed = run.modelUsed();
		this.tokensUsed = run.tokensUsed();
		// The precision of PostgreSQL, so the saved time is the same as the returned one
		this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
		run.edgeCases().forEach(edge -> this.edgeCases.add(new EdgeCase(edge)));
	}

	UUID getId() {
		return id;
	}

	String getSourceName() {
		return sourceName;
	}

	String getSourceUrl() {
		return sourceUrl;
	}

	Framework getFramework() {
		return framework;
	}

	String getSourceCode() {
		return sourceCode;
	}

	List<OtherFile> getOtherFiles() {
		return otherFiles;
	}

	String getGeneratedTestCode() {
		return generatedTestCode;
	}

	String getModelUsed() {
		return modelUsed;
	}

	Integer getTokensUsed() {
		return tokensUsed;
	}

	Instant getCreatedAt() {
		return createdAt;
	}

	List<EdgeCase> getEdgeCases() {
		return edgeCases;
	}

	ExecutionStatus getExecutionStatus() {
		return executionStatus;
	}

	String getExecutionDetail() {
		return executionDetail;
	}

	RepairStatus getRepairStatus() {
		return repairStatus;
	}

	List<TestResult> getTestResults() {
		return testResults;
	}

}
