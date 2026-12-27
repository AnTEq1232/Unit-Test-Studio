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
@Table(name = "edge_cases")
class EdgeCase {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	private String title;

	@Enumerated(EnumType.STRING)
	private EdgeCaseCategory category;

	private String description;

	/** Null, like failsIf, for runs saved before tests were explained one by one. */
	private String testName;

	private String failsIf;

	protected EdgeCase() {
	}

	EdgeCase(NewTestRun.NewEdgeCase edge) {
		this.title = edge.title();
		this.category = edge.category();
		this.description = edge.description();
		this.testName = edge.testName();
		this.failsIf = edge.failsIf();
	}

	UUID getId() {
		return id;
	}

	String getTitle() {
		return title;
	}

	EdgeCaseCategory getCategory() {
		return category;
	}

	String getDescription() {
		return description;
	}

	String getTestName() {
		return testName;
	}

	String getFailsIf() {
		return failsIf;
	}

}
