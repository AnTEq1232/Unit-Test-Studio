package com.unittests.studio.history;

/** The state of the only repair of tests that were written incorrectly. */
public enum RepairStatus {

	/** Never saved: the tests need a repair, and nobody has tried it yet. */
	POSSIBLE,
	/** Also stays when the application was stopped in the middle, so the attempt is not repeated. */
	STARTED, REPAIRED,
	/** The first tests were kept. */
	FAILED

}
