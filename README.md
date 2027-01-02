# Unit Test Studio

[![Tests](https://github.com/AnTEq1232/Unit-Test-Studio/actions/workflows/tests.yml/badge.svg?branch=main)](https://github.com/AnTEq1232/Unit-Test-Studio/actions/workflows/tests.yml?query=branch%3Amain)

A web application that generates unit tests and a list of edge cases for pasted code or a file from a public GitHub repository. A portfolio project, run locally.

Every test is explained in plain words. It supports Java (JUnit 5 and Mockito) and TypeScript or JavaScript (Vitest and React Testing Library). The tests are also run right away, in a container without internet access, and a failed test may show a bug in the pasted code.

![Generating tests for a sample class, looking at the edge cases, opening a file from GitHub, and switching to the light theme](docs/demo.gif)

_The recording shows the real interface with a saved, unchanged answer from Gemini (`gemini-3.5-flash-lite`), which took 2 seconds. On the free plan an answer can also take a few minutes._

**Built with:** Java 21, Spring Boot 4, PostgreSQL 16, React 19, TypeScript, Tailwind CSS, Monaco Editor, Google Gemini API, Docker Compose.

## Running it

You need Docker Desktop, Git and a free Gemini API key from [Google AI Studio](https://aistudio.google.com/apikey). The commands are for PowerShell, in the project folder.

1. Copy the settings, then set your own `POSTGRES_PASSWORD` and the `GEMINI_API_KEY` in `.env`:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Start everything. The first time takes a few minutes, because Docker downloads and builds the parts:

   ```powershell
   docker compose up -d --build --wait
   ```

3. Open `http://127.0.0.1:3000`. If another program uses this port, change `APP_PORT` in `.env`.

To stop it: `docker compose down`. The history is kept. To see what the backend reports: `docker compose logs backend`.

The application is meant for your own computer. It is reachable only from there, has no logins, and the free Gemini plan does not allow offering it to other people in the EEA, Switzerland and the United Kingdom.

Everyone who runs it uses their own Gemini key and accepts the [Gemini API terms](https://ai.google.dev/gemini-api/terms), which require you to be at least 18. On the free plan, outside the EEA, Switzerland and the United Kingdom, Google may use what you send to improve its products, and people may read it.

## How it fits together

```mermaid
flowchart LR
    B[Browser] -->|127.0.0.1:3000| N[nginx: the page]
    N -->|/api| S[Spring Boot backend]
    S --> P[(PostgreSQL)]
    S -->|file from a public repository| G[GitHub]
    S -->|code to test| A[Gemini API]
    S -->|code and tests, through socket files| R[Runners without a network: Java and JavaScript]
```

## Working on the code

You also need Java 21 and Node.js 22.22.2 or newer (24.15 or newer in version 24, or 26). Maven is not needed, because the project includes the Maven Wrapper. Each part runs in its own PowerShell window, starting in the project folder.

1. The database: `docker compose up -d --wait postgres`
2. The backend, at `http://127.0.0.1:8080`:

   ```powershell
   cd backend
   .\mvnw.cmd spring-boot:run
   ```

3. The interface, at `http://127.0.0.1:5173`, refreshed after every change:

   ```powershell
   cd frontend
   npm ci
   npm run dev
   ```

Generated tests are run only by the Docker version. With the backend started this way, the interface says that they were not run.

Tests: `.\mvnw.cmd verify` (Docker must be running) and `.\mvnw.cmd -f ..\runner\pom.xml verify` in `backend`, and `npm test` in `frontend` and, after `npm ci`, in `runner-js`. They never call the real Gemini or GitHub.

Use the `127.0.0.1` addresses and not `localhost`: a browser treats them as two different sites, each with its own history.

## How the interface works

The left panel holds the code, and the right one shows the generated tests. The "What is tested" tab explains every test: what it checks and which mistake it would catch. Clicking an explanation shows that test in the code. After the tests are run, every test has a mark, and the failed ones are at the top with the reason. Code can be pasted, dropped as a file or fetched from GitHub. When it uses other files of the project, the "Also uses" row lists them and names the missing ones. Clicking a name shows that file in the editor, where it can be changed too. `Ctrl+Enter` (`⌘+Enter` on a Mac) generates the tests. The interface talks only to the backend, through one address: nginx forwards `/api` to it, and during development Vite does the same. The code editor (Monaco) and the fonts are served locally, not from a CDN.

## How the history works

There are no logins. On the first request the backend stores a cookie with a random identifier in the browser, and keeps only its SHA-256 hash in the database. Every history query filters by that hash, so a browser sees and deletes only its own entries. Clearing cookies means losing access to the history, and entries older than 30 days are deleted automatically.

## How fetching from GitHub works

`POST /api/github/fetch` takes a link to a `.java`, `.ts`, `.tsx`, `.js` or `.jsx` file in a public repository and returns its name and code. The backend connects only to `raw.githubusercontent.com`, does not follow redirects, and stops downloading after 45,000 bytes. The code may have at most 15,000 characters, and a file that is too large gives an error instead of being cut.

To try it without the interface, run the backend as described in "Working on the code" and paste this into PowerShell:

```powershell
$api = "http://127.0.0.1:8080"
$link = "https://github.com/spring-projects/spring-petclinic/blob/main/src/main/java/org/springframework/samples/petclinic/owner/Owner.java"
$null = Invoke-WebRequest "$api/api/tests/history" -SessionVariable s -UseBasicParsing
$token = $s.Cookies.GetCookies($api)["XSRF-TOKEN"].Value
Invoke-RestMethod "$api/api/github/fetch" -Method Post -WebSession $s -Headers @{ "X-XSRF-TOKEN" = $token } -ContentType "application/json" -Body (@{ url = $link } | ConvertTo-Json) | Format-List
```

The first request only collects the CSRF token, which every `POST` must repeat in a header.

## How files that use other files work

A component often imports another one, and a class often uses other classes. Such files are added to the tested one, help Gemini to understand it, and are there when the tests are run. Only the main file is tested.

- **From GitHub:** the backend finds the files in the same repository and branch (`POST /api/github/related`), also those that are used by other added files.
- **From your computer:** drop a few files at once. The one that uses the others is tested. A missing file can be dropped later.
- **Limits:** 10 added files, 15,000 characters in each and 60,000 in all of them, with the tested one.
- **How they are found:** in TypeScript and JavaScript by the imports, also those that start with `@/` or `~/`. In Java by the imports of the same project and by the names of classes from the same package. These are guesses made from the text of the code, so a name can sometimes be reported as missing although it is not needed.

## How generating tests works

`POST /api/tests/generate` sends the code and the added files to Google Gemini, checks the answer and saves it in the history. Do not send secrets or confidential code.

- **Limits:** 15,000 characters of code. The number of generations is not limited by the application, only by your Gemini plan. To set your own limits, for example to control the cost of a paid key, change `GENERATION_LIMIT_PER_MINUTE` and `GENERATION_LIMIT_PER_DAY` in `.env` and start the application again. The daily counter is kept in the database, so a restart does not reset it.
- **Answer format:** Gemini must answer in a fixed JSON format, and the backend checks it again. A cut off or invalid answer gives an error and is not saved.
- **Instructions hidden in the code:** the code is sent separately from the instructions for the model, which is told to treat it only as data.

To try it without the interface, paste this into PowerShell. On the free plan the answer can take a few minutes:

```powershell
$api = "http://127.0.0.1:8080"
$code = "public class Discount { public static int apply(int price, int percent) { if (percent < 0 || percent > 100) throw new IllegalArgumentException(); return price - price * percent / 100; } }"
$null = Invoke-WebRequest "$api/api/tests/history" -SessionVariable s -UseBasicParsing
$token = $s.Cookies.GetCookies("$api/api/")["XSRF-TOKEN"].Value
$run = Invoke-RestMethod "$api/api/tests/generate" -Method Post -TimeoutSec 330 -WebSession $s -Headers @{ "X-XSRF-TOKEN" = $token } -ContentType "application/json" -Body (@{ sourceName = "Discount.java"; sourceCode = $code; framework = "JAVA_JUNIT5" } | ConvertTo-Json)
$run.generatedTestCode
$run.edgeCases | Format-Table category, title
```

## How running tests works

Right after generating tests, the interface calls `POST /api/tests/history/{id}/execution`. The backend passes the saved code and tests to a separate container, `runner` for Java or `runner-js` for the rest, and saves the result in the history.

- **Isolation:** the pasted code and the tests are untrusted, so the runners have no network, no keys and no access to the database. Their files are read-only, except for a small temporary folder. The backend reaches each of them through a socket file on a volume that only it and that runner share.
- **Limits:** 20 seconds for compiling and running, 640 MB of memory and one run at a time in each container.
- **Failed tests** are never changed to pass. They are shown as a possible bug in the code, unless the test itself is written incorrectly, for example when it misuses Mockito or Vitest.
- **Incorrect tests** are repaired automatically, once. When the tests do not compile, are missing, or are written incorrectly, the interface calls `POST /api/tests/history/{id}/repair` and Gemini gets the code, the tests and the problem. The new tests are run too, and replace the first ones only when they are better and every correct test has the same code and the same result. This uses one more generation of the daily limit, if you set one.
- **React, TypeScript and JavaScript:** styles and pictures imported by the code are replaced with empty ones. Types are removed and not checked, so a mistake in types is not reported.
- **Not run:** the runners know only Java 21 with JUnit 5, Mockito and AssertJ, and React 19 with Vitest and Testing Library. Code that needs another library or a missing file is marked as not run, with its name. The same happens when the code or the tests do not compile.

## Error reports

The application can report errors and timings to [Sentry](https://sentry.io). This is off until you put the addresses (DSN) of two Sentry projects in `.env`: `SENTRY_DSN` for the backend and `VITE_SENTRY_DSN` for the interface. Then run `docker compose up -d --build --wait` again. Pasted code, generated tests, cookies and the Gemini key are not sent.

Errors from the interface show shortened code, unless you also set `SENTRY_ORG`, `SENTRY_PROJECT` (the project of the interface) and `SENTRY_AUTH_TOKEN` (an organization token). Set them before building, because Docker does not repeat a build when only the token changes.

## Where things are

| Path | Contents |
|---|---|
| `CLAUDE.md` | Project decisions |
| `docs/demo.gif` | The recording shown above |
| `docker-compose.yml` | The database, the backend, the runners and the interface |
| `backend/Dockerfile`, `runner/Dockerfile`, `runner-js/Dockerfile`, `frontend/Dockerfile` | How the parts are built |
| `frontend/nginx.conf` | Serves the page and forwards `/api` |
| `.env.example` | Settings template, without real values |
| `backend/pom.xml` | Backend libraries |
| `backend/src/main/java` | Application code |
| `backend/src/main/resources/db/migration` | Migrations that create the tables |
| `backend/src/test/java` | Backend tests |
| `runner` | The program that compiles and runs generated Java tests |
| `runner-js` | The program that runs generated React, TypeScript and JavaScript tests |
| `frontend/package.json` | Interface libraries and commands |
| `frontend/src/pages/StudioPage.tsx` | The page: its state and actions |
| `frontend/src/components` | Parts of the page |
| `frontend/src/api` | Calls to the backend |
| `frontend/src/**/*.test.ts(x)` | Interface tests |

## Contributing

Bug reports, ideas and pull requests are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md), and report security problems as described in [SECURITY.md](SECURITY.md).

## Licence

[MIT](LICENSE). The third-party skills in `.claude/skills` keep their own licences, listed in [their README](.claude/skills/README.md).
