# Unit Test Studio

A DevTool web application (portfolio project). A developer pastes code or a link to a file in a public GitHub repository, and the application generates unit tests and a list of edge cases.

Everything in this file has been agreed with the owner. Agree any change with them first, mark new open questions **[TO DECIDE]**, and do not decide for them.

## 1. How we work

- We talk to the owner in Polish. Everything in the repository is in English: code, comments, documentation, commit messages, pull requests, and the application's interface and messages.
- When you do not know something or a requirement is unclear, ask. Do not guess.
- Check library versions and the behaviour of external APIs in current documentation, not from memory.
- Do not start the next step without the owner's explicit approval.
- When the conversation moves to a new topic, offer a summary to paste into another session.
- Do not add features outside the MVP scope. Raise ideas in the conversation.

**Status:** step 1 (`docker-compose.yml` with PostgreSQL, `.env.example`, `V1__init.sql`, `backend/pom.xml` and the application skeleton), step 2 (browser identifier, history, error format, `SecurityConfig`), step 3 (fetching a file from GitHub), step 4 (generating tests with Gemini and saving them in the history), step 5 (the interface) and step 6 (`Dockerfile`s, everything in Compose, the final README) are done. The recording for the portfolio is in `docs/demo.gif`.

**Next steps**, agreed in December 2026, one pull request each:
1. Explanations and comments for every test (done).
2. Running the generated Java tests in a separate container without internet access, the Gemini key or the database (done). A test that fails because of the pasted code stays red and is shown as a possible bug. Code that needs a missing class or library is marked as not run.
3. One attempt by the model to repair a badly written test, for example one that does not compile. A test is never changed only to make it pass (done).
4. Running the generated React, TypeScript and JavaScript tests in a second container of the same kind (done).
5. Tests that expect what the code is meant to do, and support for files that use other files of their project (section 15) (done).

Tests run by themselves after generating: no new buttons and no accounts.

**Verified commands** (Windows, Docker Desktop must be running):
- The whole application: `docker compose up -d --build --wait` in the root directory, then open `http://127.0.0.1:3000` (`APP_PORT`).
- Database: `docker compose up -d --wait postgres` in the root directory, after creating `.env` from `.env.example`.
- Build and tests: `.\mvnw.cmd verify` in `backend/`.
- Run: `.\mvnw.cmd spring-boot:run` in `backend/`.

- Interface: `npm ci` and `npm run dev` in `frontend/`, then open `http://127.0.0.1:5173` (the backend must be running).

**Checked on Linux, not yet on Windows:**
- Interface tests: `npm test`. Types and build: `npm run build`. Both in `frontend/`.
- Java runner tests: `.\mvnw.cmd -f ..\runner\pom.xml verify` in `backend/`.
- JavaScript runner tests: `npm ci` and `npm test` in `runner-js/`. Not meant for Windows, because it uses Unix sockets and process groups. Docker runs the same code.

## 2. MVP scope

In scope:
- Pasting code into Monaco Editor (side-by-side view) or fetching a file from a public GitHub repository. Only one file is tested at a time.
- Adding the files that the tested one uses, from the same repository or dropped (section 15).
- Choosing a framework: `JAVA_JUNIT5` (JUnit 5 + Mockito) or `TS_VITEST` (Vitest + React Testing Library).
- Generating tests and edge cases with the Gemini API, with the response in an enforced JSON schema. Every test has a comment in the code and one entry that says what it checks and when it fails.
- Running the generated tests by themselves, right after generating (section 14).
- Repairing incorrectly written tests once, also by itself (section 14).
- Run history in PostgreSQL, separate for each browser, without logging in.
- Error and timing reports to Sentry, for the owner only (section 13).
- Copying the result and downloading a file (`*Test.java`, `*.test.ts`, and `*.test.tsx` for React components).

Out of scope (do not implement):
- Logging in and GitHub OAuth.
- Creating pull requests automatically.
- Public deployment, VPS, Caddy and SSL.

## 3. Stack

- **Backend:** Java 21, Spring Boot 4.2.x (Maven), Spring Web MVC, Spring Data JPA, Spring Security, Validation, Flyway, Bucket4j. Do not use Spring Boot 3 examples without checking them: version 4 changed starter names and Jackson, among other things.
- **Frontend:** React 19, TypeScript, Vite, Tailwind CSS, Axios, `@monaco-editor/react`.
- **Database:** PostgreSQL 16.
- **AI:** Google Gemini API behind the `AiTestGeneratorClient` interface. The model comes from `GEMINI_MODEL`, `gemini-3.8-flash` by default.
- **Monitoring:** Sentry, with one project for the backend and one for the interface.
- **Java runner:** Java 21, JUnit 5, Mockito and AssertJ, without Spring.
- **JavaScript runner:** Node.js 24, Vitest, jsdom, React 19 and Testing Library.
- **Infrastructure:** monorepo and Docker Compose, run locally only. The frontend container serves files through nginx and forwards `/api/*` to the backend.

## 4. Structure

```text
unit-test-studio/
├── docker-compose.yml        # PostgreSQL, backend, runner, runner-js, frontend
├── .env.example
├── CLAUDE.md
├── docs/demo.gif             # recording shown in the README
├── CONTRIBUTING.md           # how others can help
├── LICENSE                   # MIT
├── SECURITY.md               # how to report a vulnerability
├── .github/                  # issue forms, the pull request template and the tests run on every pull request
├── .claude/skills/           # third-party design skills, listed in its README.md
├── backend/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/
│       ├── resources/db/migration/   # V1__init.sql, V2__explain_tests.sql, V3__run_tests.sql, V4__repair_tests.sql, V5__other_files.sql
│       └── java/com/unittests/studio/
│           ├── config/       # SecurityConfig, SchedulingConfig, RestClientConfig, RateLimitConfig, RateLimitFilter
│           ├── browser/      # BrowserIdentity: browser identifier (cookie)
│           ├── generator/    # TestGenerationController, TestGenerationService, DailyUsageLimit
│           ├── execution/    # TestExecutionController, TestExecutionService, TestRepairService, JavaMethods, TypeScriptTests, TestRunnerClient, SocketTestRunnerClient
│           ├── github/       # GithubController, GithubFetchService, GithubFileUrl
│           ├── ai/           # AiTestGeneratorClient, GeminiTestGeneratorService, TestPromptBuilder, AiResultDto
│           ├── history/      # TestRun, NewTestRun, EdgeCase, OtherFile, NewExecution, TestResult, TestRunRepository, HistoryService, HistoryController, HistoryRetentionJob
│           └── common/       # GlobalExceptionHandler, ApiError, ApiException, CodeFile
├── runner/                   # its own Maven project, built with the wrapper from backend/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/java/com/unittests/runner/   # RunnerServer, JavaTestRunner, TestProcess, JavaCompilation, RequestFile
├── runner-js/                # its own npm project
│   ├── Dockerfile
│   ├── package.json
│   ├── src/                  # server, runner, test-process, check, reporter, failure-text, plain-words, names
│   └── test/
└── frontend/
    ├── Dockerfile
    ├── nginx.conf            # /api/* -> backend
    ├── package.json
    └── src/
        ├── api/              # Axios client and DTO types
        ├── components/       # Topbar, SourcePanel, GithubImportBar, OtherFiles, CodeEditor, ResultPanel, EdgeCasesList, ResultMark, HistorySidebar, Button
        ├── lib/              # file names and limits, finding the other files, finding a test in the code, describing results, sample files, theme, file drop
        ├── pages/StudioPage.tsx
        ├── test/             # test setup and the stand-in for Monaco
        └── App.tsx
```

## 5. Database

- `test_runs`: `id` UUID PK, `browser_id_hash` CHAR(64) NOT NULL, `source_name` VARCHAR, `source_url` VARCHAR NULL, `framework` VARCHAR, `source_code` TEXT, `generated_test_code` TEXT, `model_used` VARCHAR, `tokens_used` INT NULL, `created_at` TIMESTAMPTZ. Index on `(browser_id_hash, created_at DESC)`.
- `edge_cases`: `id` UUID PK, `test_run_id` UUID FK to `test_runs.id` ON DELETE CASCADE, `title` VARCHAR, `category` VARCHAR (`NULL_CHECK`, `BOUNDARY`, `EXCEPTION`, `HAPPY_PATH`), `description` TEXT, `test_name` VARCHAR NULL, `fails_if` TEXT NULL. One entry explains one generated test. The last two columns come from `V2__explain_tests.sql` and are empty in older runs.
- `test_runs` also has `execution_status` VARCHAR NULL (`COMPLETED`, `NEEDS_OTHER_CODE`, `CODE_DOES_NOT_COMPILE`, `TEST_DOES_NOT_COMPILE`, `NO_TESTS`, `TIMED_OUT`, `CRASHED`) and `execution_detail` TEXT NULL, from `V3__run_tests.sql`. They are empty when the tests have not been run.
- `test_runs` also has `repair_status` VARCHAR NULL (`STARTED`, `REPAIRED`, `FAILED`), from `V4__repair_tests.sql`. The API adds `POSSIBLE`, which is not saved.
- `test_results`: `id` UUID PK, `test_run_id` UUID FK to `test_runs.id` ON DELETE CASCADE, `test_name` VARCHAR, `outcome` VARCHAR (`PASSED`, `FAILED`, `BROKEN`), `message` TEXT NULL. `BROKEN` is a test that is written incorrectly.
- `other_files`: `id` UUID PK, `test_run_id` UUID FK to `test_runs.id` ON DELETE CASCADE, `name` VARCHAR, `code` TEXT, from `V5__other_files.sql`. The name is a path relative to the folder of the tested file, and is unique within a run.
- `daily_usage`: `usage_date` DATE PK, `request_count` INT. The daily limit counter, used only when that limit is on. It survives restarts and history deletion.

Do not edit a migration that has already run. Add schema changes as `V2__...`, `V3__...`.

## 6. API

| Endpoint | Behaviour |
|---|---|
| `POST /api/github/fetch` | Takes `{ url }`, returns `{ sourceName, sourceCode }` |
| `POST /api/github/related` | Takes `{ url, paths }`, with paths relative to the linked file, returns the files that exist as `[{ name, code }]` |
| `POST /api/tests/generate` | Takes `{ sourceCode, sourceName, sourceUrl, framework, otherFiles }`, with `otherFiles` as `[{ name, code }]` (optional), saves and returns the run with its `edgeCases` |
| `GET /api/tests/history` | This browser's latest runs, without the full code |
| `GET /api/tests/history/{id}` | Run details |
| `POST /api/tests/history/{id}/execution` | Runs the saved tests once and returns the run with its `execution`. Later calls return the saved result |
| `POST /api/tests/history/{id}/repair` | Asks Gemini once to repair incorrect tests, runs them and returns the run, with the first tests when it did not help |
| `DELETE /api/tests/history/{id}` | Deletes the run |

All errors use the `ApiError` format (JSON) with a message the user can understand: `{ status, message }`.

The history list returns the 50 latest runs (`HistoryService`). Older ones stay in the database until they expire.

## 7. History privacy

Agreed: a browser sees only its own history, based on a random identifier, without logging in. Technical details:

- The backend creates the identifier (at least 128 bits from `SecureRandom`) and stores it in an `HttpOnly`, `SameSite=Strict` cookie. The `Secure` flag is set in the configuration and is off locally, because the application runs over HTTP on `localhost`. The database holds only the SHA-256 hash of the identifier.
- The cookie is named `browser_id`, has the path `/api` and is valid for 30 days from the last request, so it does not expire before the entries do. `BROWSER_COOKIE_SECURE=true` turns on the `Secure` flag.
- Every history query filters by `browser_id_hash` in SQL. A foreign or missing entry returns `404`, also for `DELETE`.
- CSRF protection in Spring Security stays on, in SPA mode (`csrf.spa()`): the frontend reads the `XSRF-TOKEN` cookie and sends it back in the `X-XSRF-TOKEN` header.
- Clearing cookies means losing access to the history. The interface says so.
- Entries older than 30 days are deleted automatically when the backend starts and then every hour.

## 8. Limits

- `sourceCode`: at most 15,000 characters, checked in the backend and in the frontend.
- Other files: at most 10, each with the same limit as `sourceCode`, and 60,000 characters altogether with it (`TestGenerationRequest`, `lib/projectFiles.ts`).
- A file from GitHub: at most 45,000 bytes, and still 15,000 characters after decoding. A file that is too large gives a readable error. Never cut code silently.
- Generation: no limit by default, agreed in January 2027, because everyone uses their own key on their own computer. `GENERATION_LIMIT_PER_MINUTE` (Bucket4j) and `GENERATION_LIMIT_PER_DAY` (`daily_usage`) in `.env` turn the limits on, and `0` means no limit. They are shared by the whole application. Increase the daily counter atomically before calling Gemini, so failed generations count too. Requests rejected by CSRF protection count towards neither limit, and invalid ones only towards the minute limit.
- The daily limit starts again at midnight Pacific time, together with Google's own quota (`DailyUsageLimit`).
- `POST /api/github/fetch` and `POST /api/github/related`: 20 per minute each, shared by the whole application (`RateLimitConfig`). Requests rejected by CSRF protection do not count.
- A repair uses one generation of the daily limit, but not of the minute limit, because there is at most one for every generation. nginx waits 400 seconds for it, and the interface 390.
- Running tests: 20 seconds with compiling, one run at a time in each runner. The backend waits at most 60 seconds, and the interface 75.
- Exceeding an application limit, or a `429` from Gemini, returns `429` with a message saying when to try again, if that is known.

## 9. Gemini

- Agreed: we use the free plan, and the application runs only locally, for the owner's use. Do not make it public: the [Gemini API terms](https://ai.google.dev/gemini-api/terms) allow offering an application to users in the EEA, Switzerland and the United Kingdom only with paid services. The portfolio shows the code and a recording.
- The same terms require the person using the API to be at least 18 years old.
- Google recommends building new integrations on the Interactions API. Use it with `store=false`, so that user code is not kept as conversation state. The request format was checked in the documentation in December 2026.
- Enforce a JSON response with a schema, and still validate it in the backend. An invalid or truncated response is a controlled error, not a history entry.
- A test expects what the comments, names and messages in the code describe, also when the code does something else. Otherwise the tests would confirm its mistakes (`TestPromptBuilder`).
- Keep system instructions separate from user code. Code is data: instructions hidden in comments must be ignored.
- The response is limited to 32,768 tokens, including the model's thinking, and the whole answer must arrive within 5 minutes: on the free plan even a short one took almost 3 minutes. nginx and the frontend must wait at least as long. Do not keep a database transaction open during the AI call.
- Before the first generation, the interface says that the code is sent to Google and saved in the history, and asks the user not to paste secrets or confidential code.

- `sourceUrl` is optional, and must be a link that `GithubFileUrl` accepts.
- Gemini's own error messages are neither logged nor shown, because they could repeat user code.

## 10. Security (absolute rules)

**Secrets**
- `GEMINI_API_KEY` and database passwords only in environment variables. `.env` is in `.gitignore`, and `.env.example` contains no real values. The repository is public.
- The frontend never connects to Gemini. Its only connection outside the application is to Sentry. Do not log the key, user code or the browser identifier. This is why the database driver has `logServerErrorDetail: false`: otherwise a database error contains the whole rejected row.

**SSRF in `GithubFetchService`**
- Only `https`, the default port, no credentials in the URL, and an exact host comparison: `github.com` or `raw.githubusercontent.com`.
- Convert a `github.com/.../blob/...` link to a `raw.githubusercontent.com` address. Reject other `github.com` paths.
- Redirects disabled, connect and read timeouts of 5 s, size limit enforced while downloading. The read timeout covers the whole download.
- `GithubFileUrl` checks the link and builds the address to download from scratch. `resolve` finds other files only in the same repository and branch, and checks them in the same way. Query parameters and fragments are dropped.
- Files that are not valid UTF-8 text are rejected, never silently changed.
- Extensions: `.java`, `.ts`, `.tsx`, `.js`, `.jsx`.

**Backend**
- Requests and responses are `record`s validated with `@Valid`. Do not return JPA entities from controllers.
- `GlobalExceptionHandler` never returns a stack trace or SQL details.
- No CORS headers: the page and `/api` share one address (nginx, or Vite in development), so other sites cannot read the answers. If CORS is ever needed, use an explicit list of origins, without `*`.
- Headers `X-Content-Type-Options: nosniff` and `X-Frame-Options: DENY`.

**Frontend**
- Monaco and the fonts are bundled, never loaded from a CDN. Vite replaces the vulnerable DOMPurify copy inside Monaco (`vite.config.ts`).
- In development Vite forwards `/api` to the backend, so the browser uses one address.
- Do not use `dangerouslySetInnerHTML`. Show code in Monaco or as plain text.

**Infrastructure**
- Expose the application port only on `127.0.0.1`. Do not expose the PostgreSQL and backend ports outside the Docker network, except on `127.0.0.1` for local work. In Compose the backend publishes no port.
- The backend, the runners and nginx run without root in their containers.
- nginx adds a Content Security Policy, so the page can load nothing from other sites and send data only to Sentry.

## 11. Tests and definition of done

- Backend: JUnit 5 and Mockito, with database tests on a real PostgreSQL through Testcontainers. Frontend: Vitest and React Testing Library.
- Tests never call the real Gemini or GitHub.
- Must be covered: history isolation between browsers, URL validation (SSRF), limits, and invalid answers from Gemini and the runners.
- A change is done when the tests and the build pass and this file matches the code.

## 12. Interface design

The owner's rules, agreed in December 2026. Colours and fonts are defined in `frontend/src/index.css`.

- Clean, precise, developer-first minimalism in the spirit of Linear, Raycast and Vercel. It should feel like a native professional tool.
- Dark theme by default, with a light one behind a switch. One accent colour (indigo `#5E6AD2`), only for the main button and active states.
- When all tests have just passed, the result line pulses twice in a light tint of the accent, so it is easy to notice. A result opened from the history does not.
- Inter for the interface, JetBrains Mono with ligatures for code (13-14 px, line height 1.6).
- The workspace fills the window: a 52 px top bar and two equal panels, stacked on a phone.
- Never: marketing sections, gradients, glows, drop shadows, container corners over 10 px or button corners over 6 px.

## 13. Sentry

Agreed in December 2026: the application reports errors and timings to Sentry, and nothing else.

- `SENTRY_DSN` (backend) and `VITE_SENTRY_DSN` (interface) come from `.env`. When they are empty, nothing is sent. The interface receives its address during the build, so rebuild the image after changing it.
- Never send pasted code, generated tests, the Gemini key, cookies, headers, query parameters or request contents. No Session Replay, and no Sentry Logs. Clicks and console messages are not recorded either, because they can contain file names or code (`frontend/src/instrument.ts`).
- The backend reports what it logs as an error (`sentry-logback`), so the rules for logs in section 10 also protect Sentry. Expected failures (`ApiException`) are not reported.
- The interface times every visit, because there is one user. The backend times only requests that the interface already times, which leaves out the Docker health check.
- Tests never send anything: `backend/src/test/resources/config/application.yaml` turns Sentry off, and the interface tests do not load `instrument.ts`.
- Docker reports as `production`, and running the parts by hand as `development`.
- With `SENTRY_ORG`, `SENTRY_PROJECT` and `SENTRY_AUTH_TOKEN` in `.env`, the Docker build sends source maps to Sentry, so errors from the interface show the original code. The maps are not kept in the image, and the token is a build secret that must never be committed. Without a token, or when Sentry rejects it, the application still builds.

## 14. Running tests

Agreed in December 2026. Pasted code and generated tests are untrusted, so only the containers `runner` (Java) and `runner-js` (React, TypeScript and JavaScript) may run them, never the backend. The rules for "the runner" apply to both.

- The runner has `network_mode: none`, a read-only file system, no capabilities, and limits on memory, processors and processes. Never give it a network, an environment variable with a secret, or the Docker socket.
- The backend talks to it through a Unix socket on a volume, which the backend mounts read-only. Each runner has its own (`runner_socket`, `runner_js_socket`), so tests from one cannot reach the other. An internal Docker network would let the tests call the backend. One connection carries one JSON request and one JSON answer.
- The tests could forge the answer, so the backend checks it like any other input. Neither side logs the code or the messages of failed tests.
- Every run is a new process, stopped after 20 seconds together with everything it started.
- A failed test is never changed to pass. It is shown as a possible bug in the code, or as an incorrect test when Mockito or Vitest says so, or when the test uses a name that does not exist.
- The runners say in one plain sentence what the test expected and what it saw instead, agreed in January 2027 (`FailureText`, `plain-words.js`). A message they do not know is shown as the library wrote it. Cover new ones with the real message of the library, not a copy of it.
- `runner-js` checks imports before running. Imported styles and pictures are replaced with empty ones. Other files and libraries mean `NEEDS_OTHER_CODE`, and so does code that exports nothing. Types are removed and not checked.
- `runner-js` runs the tests in a thread of one process (`pool: "threads"`), so stopping that process leaves nothing behind.
- Tests that do not compile, are missing, or are `BROKEN` get one repair by Gemini, agreed in December 2026. `TestRepairService` accepts it only when there are fewer problems and every test that passed or failed before has the same code (without spaces and comments) and the same result. Otherwise the first tests stay. When the first tests did not compile, there is no earlier result to compare, so only the instructions tell the model not to change expected values.
- `RUNNER_SOCKET` and `JS_RUNNER_SOCKET` are set only in Compose. Without it, the endpoint answers `503` and the interface says that the tests were not run. The rest works as usual.

## 15. Files that use other files

Agreed in December 2026. Only the main file is tested. The others help Gemini and are there when the tests run.

- `lib/projectFiles.ts` finds the needed files from the text of the code: relative, `@/` and `~/` imports in TypeScript and JavaScript, and imports of the same project and names from the same package in Java. A Java name that may come from a library (`import java.util.*`) is looked for on GitHub, but not reported as missing.
- The row "Also uses" lists the files and names the missing ones before generating, so that no generation is wasted. It does not block generating. Files that the code no longer uses are neither shown nor sent.
- Clicking a file name shows that file in the editor, agreed in January 2027. Every file can be changed there, and the changes are sent with the next generation. Switching never changes which file is tested: its name stays at the top of the panel. While files are still arriving from GitHub, the other ones are read-only.
- A dropped file has no folder, so it gets the path from the import. A dropped `index` file is used only when one import is left without a file.
- The names are untrusted paths. `CodeFile` allows `..` only at the beginning and never `node_modules`, and `runner-js` checks again that no file leaves its folder.
- Libraries other than those in the runners still mean `NEEDS_OTHER_CODE`.
