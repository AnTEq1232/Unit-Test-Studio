package com.unittests.runner;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.unittests.runner.RunResult.Outcome;
import com.unittests.runner.RunResult.TestResult;
import org.junit.jupiter.api.Test;

/** What a person reads about a failed test, with the real messages of the libraries. */
class FailureTextTests {

	private static final String CODE = """
			class A {
			    static int one() { return 1; }
			    static void boom() { throw new IllegalStateException("Bad state"); }
			}
			interface Dep { void save(String text); }
			""";

	private static final String IMPORTS = """
			import static org.assertj.core.api.Assertions.assertThat;
			import static org.assertj.core.api.Assertions.assertThatCode;
			import static org.assertj.core.api.Assertions.assertThatThrownBy;
			import static org.junit.jupiter.api.Assertions.*;
			import static org.mockito.Mockito.*;
			import java.util.List;
			import org.junit.jupiter.api.Test;
			""";

	@Test
	void junit() throws Exception {
		assertMessages(Map.ofEntries(
				Map.entry("assertEquals(2, A.one());", "Expected 2, but got 1."),
				Map.entry("assertEquals(2, A.one(), \"Wrong number\");", "Wrong number. Expected 2, but got 1."),
				Map.entry("assertEquals(\"\", \"b\");", "Expected \"\", but got \"b\"."),
				Map.entry("assertEquals(1L, (Object) 1);", "Expected 1 (Long), but got 1 (Integer)."),
				Map.entry("assertSame(new String(\"a\"), new String(\"a\"));",
						"Expected the same object, but got another one that looks the same: \"a\"."),
				Map.entry("assertTrue(A.one() > 2, \"Must be big.\");", "Must be big. Expected true, but got false."),
				Map.entry("assertNotNull(null);", "Expected a value, but got null."),
				Map.entry("assertNotEquals(1, A.one());", "Expected anything except 1, but got 1."),
				Map.entry("assertThrows(IllegalArgumentException.class, () -> A.one());",
						"Expected IllegalArgumentException, but nothing was thrown."),
				Map.entry("assertThrows(IllegalArgumentException.class, () -> A.boom());",
						"Expected IllegalArgumentException, but got IllegalStateException: Bad state."),
				Map.entry("assertDoesNotThrow(() -> A.boom());",
						"Expected no exception, but the code threw IllegalStateException: Bad state."),
				Map.entry("assertArrayEquals(new int[]{1, 2}, new int[]{1, 3});", "Expected 2 at position [1], but got 3."),
				Map.entry("assertArrayEquals(new int[]{1, 2}, new int[]{1});", "Expected a length of 2, but got 1."),
				Map.entry("assertAll(() -> assertEquals(1, 2), () -> assertTrue(false));",
						"Expected 1, but got 2. 1 more check failed."),
				Map.entry("fail(\"Nope\");", "Nope"), Map.entry("fail();", "The test failed without a message.")));
	}

	@Test
	void mockito() throws Exception {
		assertMessages(Map.of(
				"Dep dep = mock(Dep.class); verify(dep).save(\"x\");",
				"Expected the call dep.save(\"x\"), but it was never made.",
				"Dep dep = mock(Dep.class); dep.save(\"y\"); verify(dep).save(\"x\");",
				"Expected the call dep.save(\"x\"), but got dep.save(\"y\").",
				"Dep dep = mock(Dep.class); dep.save(\"x\"); verify(dep, times(2)).save(\"x\");",
				"Expected the call dep.save(\"x\") 2 times, but it was made 1 time.",
				"Dep dep = mock(Dep.class); dep.save(\"x\"); dep.save(\"x\"); verify(dep).save(\"x\");",
				"Expected the call dep.save(\"x\") 1 time, but it was made 2 times.",
				"Dep dep = mock(Dep.class); dep.save(\"x\"); verify(dep, never()).save(\"x\");",
				"Expected no call dep.save(\"x\"), but it was made.",
				"Dep dep = mock(Dep.class); dep.save(\"x\"); verifyNoInteractions(dep);",
				"The code used 'dep' in a way that the test did not expect.",
				"Dep dep = mock(Dep.class); dep.save(\"x\"); verifyNoMoreInteractions(dep);",
				"The code used 'dep' in a way that the test did not expect."));
	}

	@Test
	void assertJ() throws Exception {
		assertMessages(Map.ofEntries(
				Map.entry("assertThat(A.one()).isEqualTo(3);", "Expected 3, but got 1."),
				Map.entry("assertThat(A.one()).as(\"Number of items\").isEqualTo(3);",
						"Number of items. Expected 3, but got 1."),
				Map.entry("assertThat(\"b\").isEqualTo(\"a\");", "Expected \"a\", but got \"b\"."),
				Map.entry("assertThat(\"abc\").contains(\"z\");", "Expected \"abc\" to contain \"z\"."),
				Map.entry("assertThat(A.one()).isGreaterThan(3);", "Expected 1 to be greater than 3."),
				Map.entry("assertThat(A.one()).isBetween(3, 5);", "Expected 1 to be between [3, 5]."),
				Map.entry("assertThat(List.of(1, 2)).contains(3);",
						"Expected [1, 2] to contain [3] but could not find the following element(s) [3]."),
				Map.entry("assertThat(List.of(1, 2)).hasSize(3);", "Expected a size of 3, but got 2: [1, 2]."),
				Map.entry("assertThat(List.of(1)).isEmpty();", "Expected an empty value, but got [1]."),
				Map.entry("assertThat(List.of()).isNotEmpty();", "Expected a value that is not empty, but it is empty."),
				Map.entry("assertThat((Object) null).isNotNull();", "Expected a value, but got null."),
				Map.entry("assertThatThrownBy(() -> A.one()).isInstanceOf(IllegalStateException.class);",
						"Expected the code to throw an exception, but it did not."),
				Map.entry("assertThatThrownBy(() -> A.boom()).isInstanceOf(IllegalArgumentException.class);",
						"Expected IllegalArgumentException, but got IllegalStateException: Bad state."),
				Map.entry("assertThatThrownBy(() -> A.boom()).hasMessage(\"Good\");",
						"Expected \"Good\", but got \"Bad state\"."),
				Map.entry("assertThatThrownBy(() -> A.boom()).hasMessageContaining(\"Good\");",
						"Expected the message \"Bad state\" to contain \"Good\"."),
				Map.entry("assertThatCode(() -> A.boom()).doesNotThrowAnyException();",
						"Expected no exception, but the code threw IllegalStateException: Bad state.")));
	}

	/** Every key is the body of a test that fails, and its value is the message. */
	private static void assertMessages(Map<String, String> messages) throws Exception {
		StringBuilder test = new StringBuilder(IMPORTS).append("class ATest {\n");
		Map<String, TestResult> expected = new LinkedHashMap<>();
		messages.forEach((body, message) -> {
			String name = "test" + expected.size();
			test.append("@Test void ").append(name).append("() { ").append(body).append(" }\n");
			expected.put(name, new TestResult(name, Outcome.FAILED, message));
		});

		RunResult result = new JavaTestRunner(Duration.ofSeconds(20))
			.run(new RunRequest(CODE, List.of(), test.append("}").toString()));

		assertThat(result.detail()).isNull();
		assertThat(result.tests()).containsExactlyInAnyOrderElementsOf(expected.values());
	}

}
