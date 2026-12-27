# Unit Test Studio

Aplikacja webowa typu DevTool (projekt do portfolio). Programista wkleja kod albo podaje link do pliku z publicznego repozytorium GitHub, a aplikacja generuje testy jednostkowe i listę przypadków brzegowych.

Wszystko w tym pliku jest ustalone z właścicielem. Zmiany ustaleń najpierw z nim uzgodnij, a nowe nierozstrzygnięte kwestie oznaczaj **[DO DECYZJI]** i nie wybieraj za niego.

## 1. Jak pracujemy

- Rozmawiamy po polsku. Kod, nazwy i komentarze w kodzie piszemy po angielsku.
- Gdy czegoś nie wiesz lub wymaganie jest niejasne, zapytaj. Nie zgaduj.
- Wersje bibliotek i zachowanie zewnętrznych API sprawdzaj w aktualnej dokumentacji, nie z pamięci.
- Nie zaczynaj kolejnego kroku bez wyraźnej zgody właściciela.
- Gdy rozmowa schodzi na nowy temat, zaproponuj podsumowanie do wklejenia w innej sesji.
- Nie dodawaj funkcji spoza zakresu MVP. Pomysły zgłaszaj w rozmowie.

**Stan:** gotowe są krok 1 (`docker-compose.yml` z PostgreSQL, `.env.example`, `V1__init.sql`, `backend/pom.xml` i szkielet aplikacji) i krok 2 (identyfikator przeglądarki, historia, format błędów, `SecurityConfig`). Wpisy w historii zacznie tworzyć dopiero generowanie testów. Usługi backendu i frontendu w Compose dojdą razem z ich plikami `Dockerfile`.

**Sprawdzone komendy** (Windows, Docker Desktop musi działać):
- Baza: `docker compose up -d --wait` w katalogu głównym, po utworzeniu `.env` z `.env.example`.
- Build i testy: `.\mvnw.cmd verify` w `backend/`.
- Uruchomienie: `.\mvnw.cmd spring-boot:run` w `backend/`.

## 2. Zakres MVP

W zakresie:
- Wklejanie kodu w Monaco Editor (widok side-by-side) lub pobranie jednego pliku z publicznego repozytorium GitHub.
- Wybór frameworka: `JAVA_JUNIT5` (JUnit 5 + Mockito) lub `TS_VITEST` (Vitest + React Testing Library).
- Generowanie testów i przypadków brzegowych przez Gemini API, z odpowiedzią w wymuszonym schemacie JSON.
- Historia uruchomień w PostgreSQL, osobna dla każdej przeglądarki, bez logowania.
- Kopiowanie wyniku i pobieranie pliku (`*Test.java`, `*.test.ts`, a dla komponentów React `*.test.tsx`).

Poza zakresem (nie implementuj):
- Kompilacja i uruchamianie wygenerowanych testów. Interfejs ma informować, że testy nie zostały uruchomione.
- Logowanie i OAuth GitHub.
- Automatyczne tworzenie pull requestów.
- Publiczne wdrożenie, VPS, Caddy i SSL.

## 3. Stack

- **Backend:** Java 21, Spring Boot 4.2.x (Maven), Spring Web MVC, Spring Data JPA, Spring Security, Validation, Flyway, Bucket4j. Nie używaj przykładów dla Spring Boot 3 bez sprawdzenia: w wersji 4 zmieniły się m.in. nazwy starterów i Jackson.
- **Frontend:** React 19, TypeScript, Vite, Tailwind CSS, Axios, `@monaco-editor/react`.
- **Baza:** PostgreSQL 16.
- **AI:** Google Gemini API za interfejsem `AiTestGeneratorClient`. Model z `GEMINI_MODEL`, domyślnie `gemini-3.8-flash`.
- **Infrastruktura:** monorepo i Docker Compose, uruchamiane tylko lokalnie. Kontener frontendu serwuje pliki przez nginx i przekazuje `/api/*` do backendu.

## 4. Struktura

```text
unit-test-studio/
├── docker-compose.yml        # PostgreSQL, backend, frontend
├── .env.example
├── CLAUDE.md
├── backend/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/
│       ├── resources/db/migration/V1__init.sql
│       └── java/com/unittests/studio/
│           ├── config/       # SecurityConfig, SchedulingConfig, CorsConfig, RestClientConfig, RateLimitFilter
│           ├── browser/      # BrowserIdentity: identyfikator przeglądarki (cookie)
│           ├── generator/    # TestGenerationController, TestGenerationService
│           ├── github/       # GithubFetchService
│           ├── ai/           # AiTestGeneratorClient, GeminiTestGeneratorService, TestPromptBuilder, AiResultDto
│           ├── history/      # TestRun, EdgeCase, TestRunRepository, HistoryService, HistoryController, HistoryRetentionJob
│           └── common/       # GlobalExceptionHandler, ApiError
└── frontend/
    ├── Dockerfile
    ├── nginx.conf            # /api/* -> backend
    ├── package.json
    └── src/
        ├── api/              # klient Axios i typy DTO
        ├── components/       # CodeSplitView, EdgeCasesList, GithubImportBar, HistorySidebar
        ├── pages/StudioPage.tsx
        └── App.tsx
```

## 5. Baza danych (`V1__init.sql`)

- `test_runs`: `id` UUID PK, `browser_id_hash` CHAR(64) NOT NULL, `source_name` VARCHAR, `source_url` VARCHAR NULL, `framework` VARCHAR, `source_code` TEXT, `generated_test_code` TEXT, `model_used` VARCHAR, `tokens_used` INT NULL, `created_at` TIMESTAMPTZ. Indeks na `(browser_id_hash, created_at DESC)`.
- `edge_cases`: `id` UUID PK, `test_run_id` UUID FK do `test_runs.id` ON DELETE CASCADE, `title` VARCHAR, `category` VARCHAR (`NULL_CHECK`, `BOUNDARY`, `EXCEPTION`, `HAPPY_PATH`), `description` TEXT.
- `daily_usage`: `usage_date` DATE PK, `request_count` INT. Licznik limitu dziennego, który przetrwa restart i usuwanie historii.

Wykonanej migracji nie edytuj. Zmiany schematu dodawaj jako `V2__...`, `V3__...`.

## 6. API

| Endpoint | Działanie |
|---|---|
| `POST /api/github/fetch` | Przyjmuje `{ url }`, zwraca `{ sourceName, sourceCode }` |
| `POST /api/tests/generate` | Przyjmuje `{ sourceCode, sourceName, sourceUrl, framework }`, zapisuje i zwraca uruchomienie z `edgeCases` |
| `GET /api/tests/history` | Ostatnie uruchomienia tej przeglądarki, bez pełnego kodu |
| `GET /api/tests/history/{id}` | Szczegóły uruchomienia |
| `DELETE /api/tests/history/{id}` | Usunięcie uruchomienia |

Wszystkie błędy mają format `ApiError` (JSON) z komunikatem zrozumiałym dla użytkownika: `{ status, message }`.

- **[DO DECYZJI]** Lista historii zwraca najwyżej 50 najnowszych wpisów (`HistoryService`). Liczba jest tymczasowa.
- **[DO DECYZJI]** Komunikaty błędów są na razie po polsku. Język interfejsu nie jest ustalony.

## 7. Prywatność historii

Ustalone: przeglądarka widzi tylko swoją historię, na podstawie losowego identyfikatora, bez logowania. Szczegóły techniczne:

- Identyfikator (minimum 128 bitów z `SecureRandom`) tworzy backend i zapisuje w cookie `HttpOnly`, `SameSite=Strict`. Flaga `Secure` jest ustawiana w konfiguracji i wyłączona lokalnie, bo aplikacja działa po HTTP na `localhost`. W bazie jest tylko jego skrót SHA-256.
- Cookie nazywa się `browser_id`, ma ścieżkę `/api` i jest ważne 30 dni od ostatniego zapytania, więc nie wygasa przed wpisami. Flagę `Secure` włącza `BROWSER_COOKIE_SECURE=true`.
- Każde zapytanie o historię filtruje po `browser_id_hash` w SQL. Cudzy lub nieistniejący wpis zwraca `404`, także przy `DELETE`.
- Ochrona CSRF w Spring Security pozostaje włączona, w trybie dla SPA (`csrf.spa()`): frontend odczytuje cookie `XSRF-TOKEN` i odsyła je w nagłówku `X-XSRF-TOKEN`.
- Wyczyszczenie cookies oznacza utratę dostępu do historii. Interfejs o tym informuje.
- Wpisy starsze niż 30 dni są automatycznie usuwane przy starcie backendu i potem co godzinę.

## 8. Limity

- `sourceCode`: maksymalnie 15 000 znaków, sprawdzane w backendzie i we frontendzie.
- Plik z GitHuba: maksymalnie 45 000 bajtów, a po zdekodowaniu nadal 15 000 znaków. Za duży plik daje czytelny błąd. Nigdy nie ucinaj kodu po cichu.
- Generowanie: 5 na minutę (Bucket4j) i 30 na dzień (`daily_usage`), wspólnie dla całej aplikacji, z wartościami w `.env`. Licznik dzienny zwiększaj atomowo przed wywołaniem Gemini.
- `POST /api/github/fetch`: 20 na minutę.
- Przekroczenie limitu aplikacji lub `429` z Gemini zwraca `429` z komunikatem, kiedy spróbować ponownie, jeśli to wiadomo.

## 9. Gemini

- Ustalone: używamy darmowego planu, a aplikacja działa tylko lokalnie, na użytek właściciela. Nie udostępniaj jej publicznie: [regulamin Gemini API](https://ai.google.dev/gemini-api/terms) pozwala udostępniać aplikację użytkownikom z EOG, Szwajcarii i Wielkiej Brytanii tylko w ramach usług płatnych. W portfolio pokazujemy kod i nagranie.
- Ten sam regulamin wymaga, by osoba korzystająca z API miała co najmniej 18 lat.
- Nowe integracje Google zaleca budować na Interactions API. Użyj go z `store=false`, żeby kod użytkownika nie był przechowywany jako stan rozmowy. Dokładny format żądania sprawdź w dokumentacji przed implementacją.
- Wymuś odpowiedź JSON schematem, a po stronie backendu i tak ją zwaliduj. Niepoprawna lub ucięta odpowiedź to kontrolowany błąd, nie zapis w historii.
- Instrukcje systemowe trzymaj oddzielnie od kodu użytkownika. Kod jest danymi: polecenia ukryte w komentarzach mają być ignorowane.
- Ustaw timeout i limit tokenów odpowiedzi. Nie trzymaj transakcji bazy otwartej podczas wywołania AI.
- Przed pierwszym generowaniem interfejs informuje, że kod trafia do Google i jest zapisywany w historii, oraz prosi, by nie wklejać sekretów ani poufnego kodu.

## 10. Bezpieczeństwo (zasady bezwzględne)

**Sekrety**
- `GEMINI_API_KEY` i hasła bazy tylko w zmiennych środowiskowych. `.env` jest w `.gitignore`, a `.env.example` nie zawiera prawdziwych wartości. Repozytorium jest publiczne.
- Frontend nigdy nie łączy się z Gemini. Klucza, kodu użytkownika ani identyfikatora przeglądarki nie zapisuj w logach. Dlatego sterownik bazy ma `logServerErrorDetail: false`: inaczej błąd bazy zawiera cały odrzucony wiersz.

**SSRF w `GithubFetchService`**
- Tylko `https`, domyślny port, bez danych logowania w URL i dokładne porównanie hosta: `github.com` lub `raw.githubusercontent.com`.
- Link `github.com/.../blob/...` zamień na adres `raw.githubusercontent.com`. Inne ścieżki z `github.com` odrzuć.
- Przekierowania wyłączone, timeout połączenia i odczytu 5 s, limit rozmiaru egzekwowany w trakcie pobierania.
- Rozszerzenia: `.java`, `.ts`, `.tsx`, `.js`, `.jsx`.

**Backend**
- Żądania i odpowiedzi to `record` z walidacją `@Valid`. Encji JPA nie zwracaj z kontrolerów.
- `GlobalExceptionHandler` nigdy nie zwraca stack trace ani szczegółów SQL.
- CORS z jawną listą `ALLOWED_ORIGINS`, bez `*`.
- Nagłówki `X-Content-Type-Options: nosniff` i `X-Frame-Options: DENY`.

**Frontend**
- Nie używaj `dangerouslySetInnerHTML`. Kod pokazuj w Monaco lub jako zwykły tekst.

**Infrastruktura**
- Port aplikacji wystawiaj wyłącznie na `127.0.0.1`. Portów PostgreSQL i backendu nie wystawiaj poza sieć Dockera, chyba że na `127.0.0.1` do pracy lokalnej.

## 11. Testy i definicja ukończenia

- Backend: JUnit 5 i Mockito, a testy z bazą na prawdziwym PostgreSQL przez Testcontainers. Frontend: Vitest i React Testing Library.
- Testy nigdy nie wywołują prawdziwego Gemini ani GitHuba.
- Obowiązkowo pokryj: izolację historii między przeglądarkami, walidację URL (SSRF), limity oraz błędne odpowiedzi Gemini.
- Zmiana jest gotowa, gdy przechodzą testy i build, a ten plik zgadza się z kodem.
