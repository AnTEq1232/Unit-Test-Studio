package com.unittests.studio.execution;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class JavaMethodsTests {

	private static final String CODE = """
			package a;
			class ATest {
			    private final Runnable field = () -> { run(); };
			    // void commented() {}
			    @Test
			    void first() {
			        if (true) { assertEquals("} void fake() {", '{', new A().text()); }
			    }
			    @ParameterizedTest
			    @ValueSource(strings = { "a", "b" })
			    void second(String value) throws Exception {
			        String block = \"""
			            } "quoted"
			            \""";
			    }
			    @Nested
			    class Inner {
			        @Test void third() { }
			    }
			}
			""";

	@Test
	void findsMethodsWithTheirAnnotations() {
		assertThat(JavaMethods.of(CODE)).containsOnlyKeys("first", "second", "third")
			.hasEntrySatisfying("second", text -> assertThat(text).startsWith("@ParameterizedTest@ValueSource")
				.contains("{\"a\",\"b\"}")
				.endsWith("}"));
	}

	@Test
	void ignoresFormattingAndComments() {
		String formatted = CODE.replace("if (true) {", "/* why */ if (true)\n\n {  // because\n");

		assertThat(JavaMethods.of(formatted)).isEqualTo(JavaMethods.of(CODE));
	}

	@Test
	void noticesChangesInCodeAndInText() {
		assertThat(JavaMethods.of(CODE.replace("if (true)", "if (false)")).get("first"))
			.isNotEqualTo(JavaMethods.of(CODE).get("first"));
		assertThat(JavaMethods.of(CODE.replace("\"} void", "\"}  void")).get("first"))
			.isNotEqualTo(JavaMethods.of(CODE).get("first"));
		assertThat(JavaMethods.of(CODE.replace("\"a\", ", "")).get("second"))
			.isNotEqualTo(JavaMethods.of(CODE).get("second"));
	}

	@Test
	void survivesIncorrectCode() {
		assertThat(JavaMethods.of("class A { void a() { \" ")).isEmpty();
		assertThat(JavaMethods.of("}}) ' /* void")).isEmpty();
	}

}
