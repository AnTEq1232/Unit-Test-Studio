# Unit Test Studio

A web application that generates unit tests and a list of edge cases for pasted code or a file from a public GitHub repository. A portfolio project, run locally.

**Status:** the database, the run history and fetching a file from GitHub are ready in the backend. There is no interface or test generation yet, so the history is empty for now.

## Requirements

Java 21, Docker Desktop and Git. Maven is not needed, because the project includes the Maven Wrapper.

## Running it (PowerShell)

1. Copy the settings and set your own `POSTGRES_PASSWORD` in `.env`:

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

The backend runs at `http://127.0.0.1:8080`. Open in a browser:

- `http://127.0.0.1:8080/api/tests/history`: an empty history, `[]`.
- `http://127.0.0.1:8080/api/tests/history/00000000-0000-0000-0000-000000000000`: a readable `404` error.

To stop the database: `docker compose down` (the data is kept).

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

## Where things are

| Path | Contents |
|---|---|
| `CLAUDE.md` | Project decisions |
| `docker-compose.yml` | Local PostgreSQL database |
| `.env.example` | Settings template, without real values |
| `backend/pom.xml` | Backend libraries |
| `backend/src/main/java` | Application code |
| `backend/src/main/resources/db/migration` | Migrations that create the tables |
| `backend/src/test/java` | Tests |
