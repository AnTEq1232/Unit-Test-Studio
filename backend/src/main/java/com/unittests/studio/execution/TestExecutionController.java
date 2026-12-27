package com.unittests.studio.execution;

import java.util.UUID;

import com.unittests.studio.browser.BrowserIdentity;
import com.unittests.studio.history.TestRunDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TestExecutionController {

	private final TestExecutionService executions;

	private final TestRepairService repairs;

	private final BrowserIdentity browserIdentity;

	TestExecutionController(TestExecutionService executions, TestRepairService repairs,
			BrowserIdentity browserIdentity) {
		this.executions = executions;
		this.repairs = repairs;
		this.browserIdentity = browserIdentity;
	}

	/** Accepts only a saved run, never code, so nothing but generated tests can be run. */
	@PostMapping("/api/tests/history/{id}/execution")
	TestRunDetails execute(@PathVariable UUID id, HttpServletRequest request, HttpServletResponse response) {
		return executions.execute(id, browserIdentity.resolveHash(request, response));
	}

	/** Works only once for a run, and only when its tests are written incorrectly. */
	@PostMapping("/api/tests/history/{id}/repair")
	TestRunDetails repair(@PathVariable UUID id, HttpServletRequest request, HttpServletResponse response) {
		return repairs.repair(id, browserIdentity.resolveHash(request, response));
	}

}
