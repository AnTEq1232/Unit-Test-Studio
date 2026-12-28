# Contributing to Unit Test Studio

Thank you for wanting to help. Bug reports, ideas and pull requests are welcome. Please write them in English.

## Reporting a bug or suggesting an idea

Search the [existing issues](https://github.com/AnTEq1232/Unit-Test-Studio/issues?q=is%3Aissue) first, then [open a new one](https://github.com/AnTEq1232/Unit-Test-Studio/issues/new/choose) and pick a form.

Issues are public. Do not paste API keys, the contents of your `.env` file or confidential code. Report security problems privately, as described in [SECURITY.md](SECURITY.md).

## Before you write code

- For a small fix, such as a typo or an obvious bug, open a pull request straight away.
- For anything larger, open an issue first and wait for an answer, so that you do not spend time on something that will not be accepted.
- [CLAUDE.md](CLAUDE.md) holds the project's decisions. Section 2 lists what is in scope and what is not, and section 10 the security rules that every change must follow.

## Setting up

Fork the repository and clone your fork. Then follow "Running it" and "Working on the code" in the [README](README.md). Its commands are for PowerShell. On Linux and macOS use `cp` instead of `Copy-Item`, and `./mvnw` instead of `.\mvnw.cmd`.

You need your own Gemini API key only to generate tests in the running application. The automated tests never call Gemini or GitHub, so they work without a key.

## Making a change

1. Create a branch from `main`.
2. Make one change per pull request, and add or update tests for the behaviour you change.
3. Run the checks for the part you changed:

   | Part | Folder | Commands |
   |---|---|---|
   | Backend | `backend` | `./mvnw verify` (Docker must be running) |
   | Java runner | `backend` | `./mvnw -f ../runner/pom.xml verify` |
   | JavaScript runner | `runner-js` | `npm ci`, `npm test` |
   | Interface | `frontend` | `npm ci`, `npm test`, `npm run build` |

4. Update the README or `CLAUDE.md` if your change makes them out of date.
5. Open a pull request to `main` and fill in the template.

GitHub runs the same checks on every pull request. The owner reviews every pull request and is the only person who merges into `main`.

A few rules that are easy to miss:

- Code, comments, documentation, commit messages and the application's texts are in English.
- Do not edit a database migration that already exists. Add a new one, such as `V2__describe_the_change.sql`.
- Do not change the third-party files in `.claude/skills`. They have their own authors and licences.

## Licence of your contribution

By contributing, you agree that your work is shared under the project's [MIT licence](LICENSE).
