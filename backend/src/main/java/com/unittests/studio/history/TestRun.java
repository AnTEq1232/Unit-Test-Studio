package com.unittests.studio.history;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "test_runs")
class TestRun {

	@Id
	private UUID id;

	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(length = 64)
	private String browserIdHash;

	private String sourceName;

	private String sourceUrl;

	@Enumerated(EnumType.STRING)
	private Framework framework;

	private String sourceCode;

	private String generatedTestCode;

	private String modelUsed;

	private Integer tokensUsed;

	private Instant createdAt;

	@OneToMany
	@JoinColumn(name = "test_run_id")
	@OrderBy("category, title")
	private List<EdgeCase> edgeCases = new ArrayList<>();

	protected TestRun() {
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

}
