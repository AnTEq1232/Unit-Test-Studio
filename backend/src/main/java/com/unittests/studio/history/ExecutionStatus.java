package com.unittests.studio.history;

/** How running the tests ended. The same names are used by the runner. */
public enum ExecutionStatus {

	/** The tests ran. Some of them may have failed. */
	COMPLETED,
	/** The code uses classes or libraries that are not in the file. */
	NEEDS_OTHER_CODE,
	CODE_DOES_NOT_COMPILE, TEST_DOES_NOT_COMPILE, NO_TESTS, TIMED_OUT,
	/** The process ended without a result, for example after System.exit. */
	CRASHED

}
