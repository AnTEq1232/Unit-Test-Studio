package com.unittests.studio.history;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "edge_cases")
class EdgeCase {

	@Id
	private UUID id;

	private String title;

	@Enumerated(EnumType.STRING)
	private EdgeCaseCategory category;

	private String description;

	protected EdgeCase() {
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

}
