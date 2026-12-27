package com.unittests.studio.history;

import java.util.List;
import java.util.UUID;

import com.unittests.studio.browser.BrowserIdentity;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tests/history")
class HistoryController {

	private final HistoryService history;

	private final BrowserIdentity browserIdentity;

	HistoryController(HistoryService history, BrowserIdentity browserIdentity) {
		this.history = history;
		this.browserIdentity = browserIdentity;
	}

	@GetMapping
	List<TestRunSummary> list(HttpServletRequest request, HttpServletResponse response) {
		return history.list(browserIdentity.resolveHash(request, response));
	}

	@GetMapping("/{id}")
	TestRunDetails get(@PathVariable UUID id, HttpServletRequest request, HttpServletResponse response) {
		return history.get(id, browserIdentity.resolveHash(request, response));
	}

	@DeleteMapping("/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@PathVariable UUID id, HttpServletRequest request, HttpServletResponse response) {
		history.delete(id, browserIdentity.resolveHash(request, response));
	}

}
