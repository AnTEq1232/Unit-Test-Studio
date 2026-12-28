package com.unittests.studio.execution;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TypeScriptTestsTests {

	private static final String CODE = """
			import { expect, it } from "vitest";
			// it("commented", () => {});
			const text = 'it("quoted", () => {})';
			describe("Counter", () => {
			  it("shows ) the user's name", async () => {
			    render(<Name first="A" />);
			    render(<p>Don't</p>);
			    expect(text.replace(/[/)"]/g, "")).toBe(`a ${[1].map((n) => `)${n}`)} (`);
			  });
			  test.each([
			    [1, "a"],
			  ])("adds %i", (a, b) => {
			    expect(a / 2).toBe(b);
			  });
			  it.each`
			    a    | b
			    ${1} | ${"("}
			  `('it\\'s $a', ({ a }) => {});
			  it(`plain`, () => {}, 100);
			  expect(wait(1)).toBe(submit("x"));
			});
			""";

	@Test
	void findsTestsByTheirNames() {
		assertThat(TypeScriptTests.of(CODE)).containsOnlyKeys("shows ) the user's name", "adds %i", "it's $a", "plain")
			.containsEntry("plain", "it(`plain`,()=>{},100)")
			.containsEntry("adds %i", "test.each([[1,\"a\"],])(\"adds %i\",(a,b)=>{expect(a/2).toBe(b);})");
	}

	@Test
	void ignoresFormattingAndComments() {
		String formatted = CODE.replace("async () => {", "/* why */ async ()\n=> { // because\n");

		assertThat(TypeScriptTests.of(formatted)).isEqualTo(TypeScriptTests.of(CODE));
	}

	@Test
	void noticesChangesInCodeAndInText() {
		assertThat(TypeScriptTests.of(CODE.replace("a / 2", "a / 3")).get("adds %i"))
			.isNotEqualTo(TypeScriptTests.of(CODE).get("adds %i"));
		assertThat(TypeScriptTests.of(CODE.replace("[1, \"a\"]", "[1, \"a \"]")).get("adds %i"))
			.isNotEqualTo(TypeScriptTests.of(CODE).get("adds %i"));
		assertThat(TypeScriptTests.of(CODE.replace("it(`plain`", "it.skip(`plain`")).get("plain"))
			.isNotEqualTo(TypeScriptTests.of(CODE).get("plain"));
	}

	@Test
	void survivesIncorrectCode() {
		assertThat(TypeScriptTests.of("it(\"a\", () => { ` ${ ")).isEmpty();
		assertThat(TypeScriptTests.of("}}) ' /* it(")).isEmpty();
		assertThat(TypeScriptTests.of("it.each`a`")).isEmpty();
		assertThat(TypeScriptTests.of("it(")).isEmpty();
	}

}
