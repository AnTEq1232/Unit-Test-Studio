package com.unittests.studio.history;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "test_results")
class TestResult {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	private String testName;

	@Enumerated(EnumType.STRING)
	private TestOutcome outcome;

	private String message;

	protected TestResult() {
	}

	TestResult(NewExecution.NewTestResult result) {
		this.testName = result.testName();
		this.outcome = result.outcome();
		this.message = result.message();
	}

	String getTestName() {
		return testName;
	}

	TestOutcome getOutcome() {
		return outcome;
	}

	String getMessage() {
		return message;
	}

}
