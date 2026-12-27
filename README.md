# Unit Test Studio

A web application that generates unit tests and a list of edge cases for pasted code or a file from a public GitHub repository. A portfolio project, run locally.

**Status:** the backend and the interface are ready and run locally. Next: running everything with one Docker Compose command.

## Requirements

Java 21, Node.js 22.22.2 or newer (24.15 or newer in version 24, or 26), Docker Desktop and Git. Maven is not needed, because the project includes the Maven Wrapper.

## Running it (PowerShell)

1. Copy the settings, then set your own `POSTGRES_PASSWORD` and a `GEMINI_API_KEY` from [Google AI Studio](https://aistudio.google.com/apikey) in `.env`:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Start the database:

   ```powershell
   docker compose up -d --wait
   ```

3. Run the tests and the backend (the tests need Docker to be running):

   ```powershell
   cd backend
   .\mvnw.cmd verify
   .\mvnw.cmd spring-boot:run
   ```

   The backend runs at `http://127.0.0.1:8080`. Leave this window open.

4. In a second PowerShell window, start the interface:

   ```powershell
   cd frontend
   npm ci
   npm run dev
   ```

Open `http://127.0.0.1:5173`. Use this address and not `localhost`: a browser treats them as two different sites, each with its own history.

`npm test` runs the interface tests, and `npm run build` checks the types and builds the final files.

To stop the database: `docker compose down` (the data is kept).

## How the interface works

The left panel holds the code, and the right one shows the generated tests and edge cases. Code can be pasted, dropped as a file or fetched from GitHub. `Ctrl+Enter` (`⌘+Enter` on a Mac) generates the tests. The interface talks only to the backend: during development Vite forwards `/api` to port 8080, so the browser sees one address. The code editor (Monaco) and the fonts are served locally, not from a CDN.

## How the history works

There are no logins. On the first request the backend stores a cookie with a random identifier in the browser, and keeps only its SHA-256 hash in the database. Every history query filters by that hash, so a browser sees and deletes only its own entries. Clearing cookies means losing access to the history, and entries older than 30 days are deleted automatically.

## How fetching from GitHub works

`POST /api/github/fetch` takes a link to a `.java`, `.ts`, `.tsx`, `.js` or `.jsx` file in a public repository and returns its name and code. The backend connects only to `raw.githubusercontent.com`, does not follow redirects, and stops downloading after 45,000 bytes. The code may have at most 15,000 characters, and a file that is too large gives an error instead of being cut.

To try it while the backend is running, paste this into PowerShell, in any folder:

```powershell
$api = "http://127.0.0.1:8080"
$link = "https://github.com/spring-projects/spring-petclinic/blob/main/src/main/java/org/springframework/samples/petclinic/owner/Owner.java"
$null = Invoke-WebRequest "$api/api/tests/history" -SessionVariable s -UseBasicParsing
$token = $s.Cookies.GetCookies($api)["XSRF-TOKEN"].Value
Invoke-RestMethod "$api/api/github/fetch" -Method Post -WebSession $s -Headers @{ "X-XSRF-TOKEN" = $token } -ContentType "application/json" -Body (@{ url = $link } | ConvertTo-Json) | Format-List
```

The first request only collects the CSRF token, which every `POST` must repeat in a header.

## How generating tests works

`POST /api/tests/generate` sends the code to Google Gemini, checks the answer and saves it in the history. Do not send secrets or confidential code. The generated tests have not been run.

- **Limits:** 15,000 characters of code, 5 generations per minute and 30 per day. The daily counter is kept in the database, so a restart does not reset it.
- **Answer format:** Gemini must answer in a fixed JSON format, and the backend checks it again. A cut off or invalid answer gives an error and is not saved.
- **Instructions hidden in the code:** the code is sent separately from the instructions for the model, which is told to treat it only as data.

To try it while the backend is running, paste this into PowerShell. On the free plan the answer can take a few minutes:

```powershell
$api = "http://127.0.0.1:8080"
$code = "public class Discount { public static int apply(int price, int percent) { if (percent < 0 || percent > 100) throw new IllegalArgumentException(); return price - price * percent / 100; } }"
$null = Invoke-WebRequest "$api/api/tests/history" -SessionVariable s -UseBasicParsing
$token = $s.Cookies.GetCookies("$api/api/")["XSRF-TOKEN"].Value
$run = Invoke-RestMethod "$api/api/tests/generate" -Method Post -TimeoutSec 330 -WebSession $s -Headers @{ "X-XSRF-TOKEN" = $token } -ContentType "application/json" -Body (@{ sourceName = "Discount.java"; sourceCode = $code; framework = "JAVA_JUNIT5" } | ConvertTo-Json)
$run.generatedTestCode
$run.edgeCases | Format-Table category, title
```

## Where things are

| Path | Contents |
|---|---|
| `CLAUDE.md` | Project decisions |
| `docker-compose.yml` | Local PostgreSQL database |
| `.env.example` | Settings template, without real values |
| `backend/pom.xml` | Backend libraries |
| `backend/src/main/java` | Application code |
| `backend/src/main/resources/db/migration` | Migrations that create the tables |
| `backend/src/test/java` | Backend tests |
| `frontend/package.json` | Interface libraries and commands |
| `frontend/src/pages/StudioPage.tsx` | The page: its state and actions |
| `frontend/src/components` | Parts of the page |
| `frontend/src/api` | Calls to the backend |
| `frontend/src/**/*.test.ts(x)` | Interface tests |
