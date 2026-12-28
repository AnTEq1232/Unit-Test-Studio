package com.unittests.studio.history;

import java.util.UUID;

import com.unittests.studio.common.CodeFile;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "other_files")
class OtherFile {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	private String name;

	private String code;

	protected OtherFile() {
	}

	OtherFile(CodeFile file) {
		this.name = file.name();
		this.code = file.code();
	}

	CodeFile toCodeFile() {
		return new CodeFile(name, code);
	}

	String getName() {
		return name;
	}

}
