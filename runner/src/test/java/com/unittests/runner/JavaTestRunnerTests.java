package com.unittests.runner;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import com.unittests.runner.RunRequest.OtherFile;
import com.unittests.runner.RunResult.Outcome;
import com.unittests.runner.RunResult.Status;
import com.unittests.runner.RunResult.TestResult;
import org.junit.jupiter.api.Test;

/** Starts real processes, exactly like the server does. */
class JavaTestRunnerTests {

	private static final String CODE = """
			package shop;

			public final class Discount {
			    private final Customers customers;

			    public Discount(Customers customers) {
			        this.customers = customers;
			    }

			    public int percent(long id) {
			        return customers.orders(id) > 50 ? 15 : 0;
			    }
			}

			interface Customers {
			    int orders(long id);
			}
			""";

	private static final String IMPORTS = """
			package shop;

			import static org.junit.jupiter.api.Assertions.*;
			import static org.mockito.Mockito.*;
			import org.junit.jupiter.api.*;
			import org.junit.jupiter.params.ParameterizedTest;
			import org.junit.jupiter.params.provider.ValueSource;

			""";

	private final JavaTestRunner runner = new JavaTestRunner(Duration.ofSeconds(20));

	@Test
	void showsWhichTestFoundABug() throws Exception {
		RunResult result = run(CODE, """
				class DiscountTest {
				    private final Customers customers = mock(Customers.class);

				    @Test
				    void newCustomer() {
				        assertEquals(0, new Discount(customers).percent(1));
				    }

				    @Test
				    void fiftyOrders() {
				        when(customers.orders(1)).thenReturn(50);
				        assertEquals(15, new Discount(customers).percent(1));
				    }

				    @Test
				    void fiftyOrdersInAssertJ() {
				        when(customers.orders(1)).thenReturn(50);
				        org.assertj.core.api.Assertions.assertThat(new Discount(customers).percent(1)).isEqualTo(15);
				    }
				}
				""");

		assertThat(result.status()).isEqualTo(Status.COMPLETED);
		assertThat(result.tests()).containsExactlyInAnyOrder(new TestResult("newCustomer", Outcome.PASSED, null),
				new TestResult("fiftyOrders", Outcome.FAILED, "Expected 15, but got 0."),
				new TestResult("fiftyOrdersInAssertJ", Outcome.FAILED, "Expected 15, but got 0."));
	}

	@Test
	void exceptionFromTheCodeIsAFailure() throws Exception {
		RunResult result = run("class A { int size(String s) { return s.length(); } }", """
				class ATest {
				    @Test
				    void nullText() {
				        assertEquals(0, new A().size(null));
				    }
				}
				""".indent(0), false);

		assertThat(result.tests()).singleElement().satisfies(test -> {
			assertThat(test.outcome()).isEqualTo(Outcome.FAILED);
			assertThat(test.message()).startsWith("The code threw NullPointerException: ");
		});
	}

	@Test
	void wrongUseOfMockitoIsNotBlamedOnTheCode() throws Exception {
		RunResult result = run(CODE, """
				class DiscountTest {
				    @Test
				    void broken() {
				        when("text".length()).thenReturn(1);
				    }
				}
				""");

		assertThat(result.tests()).extracting(TestResult::outcome).containsExactly(Outcome.BROKEN);
	}

	@Test
	void testWithSeveralInputsIsOneResult() throws Exception {
		RunResult result = run(CODE, """
				class DiscountTest {
				    @ParameterizedTest
				    @ValueSource(ints = {1, 2, 3})
				    void belowThree(int value) {
				        assertEquals(1, Math.min(value, 2));
				    }
				}
				""");

		assertThat(result.tests())
			.containsExactly(new TestResult("belowThree", Outcome.FAILED, "Expected 1, but got 2."));
	}

	@Test
	void failedPreparationFailsEveryTest() throws Exception {
		RunResult result = run(CODE, """
				class DiscountTest {
				    @BeforeAll
				    static void prepare() {
				        throw new IllegalStateException("no data");
				    }

				    @Test
				    void first() {
				    }

				    @Test
				    void second() {
				    }
				}
				""");

		assertThat(result.tests()).extracting(TestResult::testName).containsExactlyInAnyOrder("first", "second");
		assertThat(result.tests()).extracting(TestResult::message)
			.containsOnly("The code threw IllegalStateException: no data");
	}

	@Test
	void namesTheMissingClasses() throws Exception {
		RunResult result = run("""
				package shop;
				import com.other.Price;
				class Basket { Price total() { return Prices.sum(new Item()); } }
				""", "class BasketTest {}");

		assertThat(result).isEqualTo(RunResult.notRun(Status.NEEDS_OTHER_CODE, "Price, Item, Prices"));
	}

	@Test
	void usesOtherFilesOfTheProject() throws Exception {
		String basket = """
				package shop;
				import shop.money.Price;
				class Basket { int total(Item item) { return item.price().cents(); } Price none; }
				""";
		OtherFile item = new OtherFile("Item.java", "package shop; record Item(shop.money.Price price) {}");
		String test = IMPORTS + """
				class BasketTest {
				    @Test void total() { assertEquals(3, new Basket().total(new Item(new shop.money.Price(3)))); }
				}
				""";

		assertThat(runner.run(new RunRequest(basket, List.of(item,
				new OtherFile("money/Price.java", "package shop.money; public record Price(int cents) {}")), test)))
			.isEqualTo(new RunResult(Status.COMPLETED, null, List.of(new TestResult("total", Outcome.PASSED, null))));
		assertThat(runner.run(new RunRequest(basket, List.of(item,
				new OtherFile("money/Price.java", "package shop.money;\npublic record Price(int cents) {")), test)))
			.isEqualTo(RunResult.notRun(Status.CODE_DOES_NOT_COMPILE,
					"Price.java, line 2: reached end of file while parsing"));
	}

	@Test
	void missingLibraryIsAlsoMissingCode() throws Exception {
		RunResult result = run("package shop; import org.springframework.stereotype.*; class Basket {}",
				"class BasketTest {}");

		assertThat(result).isEqualTo(RunResult.notRun(Status.NEEDS_OTHER_CODE, "org.springframework.stereotype"));
	}

	@Test
	void saysWhereTheCodeDoesNotCompile() throws Exception {
		assertThat(run("class A {\n    int a = 1\n}", "class ATest {}"))
			.isEqualTo(RunResult.notRun(Status.CODE_DOES_NOT_COMPILE, "line 2: ';' expected"));
		assertThat(run("class A { int a = b; }", "class ATest {}").status()).isEqualTo(Status.CODE_DOES_NOT_COMPILE);
	}

	@Test
	void saysWhereTheTestDoesNotCompile() throws Exception {
		RunResult result = run(CODE, "class DiscountTest { @Test void a() { new Discount(); } }");

		assertThat(result.status()).isEqualTo(Status.TEST_DOES_NOT_COMPILE);
		assertThat(result.detail()).startsWith("line ");
	}

	@Test
	void fileWithoutTestsIsReported() throws Exception {
		assertThat(run(CODE, "class DiscountTest {}").status()).isEqualTo(Status.NO_TESTS);
	}

	@Test
	void endlessLoopIsStopped() throws Exception {
		JavaTestRunner impatient = new JavaTestRunner(Duration.ofSeconds(4));

		RunResult result = impatient.run(new RunRequest("class A { void loop() { while (true) { } } }", List.of(),
				"import org.junit.jupiter.api.Test; class ATest { @Test void loops() { new A().loop(); } }"));

		assertThat(result.status()).isEqualTo(Status.TIMED_OUT);
	}

	@Test
	void codeThatEndsTheProcessIsReported() throws Exception {
		RunResult result = run("package shop; class A { void stop() { System.exit(0); } }",
				"class ATest { @Test void stops() { new A().stop(); } }");

		assertThat(result.status()).isEqualTo(Status.CRASHED);
	}

	private RunResult run(String code, String test) throws Exception {
		return run(code, test, true);
	}

	private RunResult run(String code, String test, boolean inPackage) throws Exception {
		return runner.run(new RunRequest(code, List.of(), (inPackage ? IMPORTS : IMPORTS.replace("package shop;", "")) + test));
	}

}
