package com.unittests.studio.history;

public enum TestOutcome {

	PASSED,
	/** The code did something else than the test expected, which may be a bug in the code. */
	FAILED,
	/** The test itself is written incorrectly, so it says nothing about the code. */
	BROKEN

}
