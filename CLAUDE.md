# Unit Test Studio

Aplikacja webowa typu DevTool (projekt do portfolio). Programista wkleja kod albo podaje link do pliku z publicznego repozytorium GitHub, a aplikacja generuje testy jednostkowe i listę przypadków brzegowych.

Oznaczenia: **[PROPOZYCJA]** to rozwiązanie zaproponowane przez Claude, które właściciel może zmienić. **[DO DECYZJI]** czeka na odpowiedź właściciela: nie wybieraj za niego.

## 1. Jak pracujemy

- Rozmawiamy po polsku. Kod, nazwy i komentarze w kodzie piszemy po angielsku **[PROPOZYCJA]**.
- Gdy czegoś nie wiesz lub wymaganie jest niejasne, zapytaj. Nie zgaduj.
- Wersje bibliotek i zachowanie zewnętrznych API sprawdzaj w aktualnej dokumentacji, nie z pamięci.
- Nie zaczynaj kolejnego kroku bez wyraźnej zgody właściciela.
- Gdy rozmowa schodzi na nowy temat, zaproponuj podsumowanie do wklejenia w innej sesji.
- Nie dodawaj funkcji spoza zakresu MVP. Pomysły zgłaszaj w rozmowie.

**Stan:** repozytorium zawiera tylko README i ten plik. Krok 1 (`docker-compose.yml`, `Caddyfile`, `.env.example`, `V1__init.sql`, `backend/pom.xml`) nie jest rozpoczęty. Po jego wykonaniu dopisz tutaj sprawdzone komendy budowania, testów i uruchamiania.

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

## 3. Stack

- **Backend:** Java 21, Spring Boot 4.1.x (Maven), Spring Web MVC, Spring Data JPA, Spring Security, Validation, Flyway, Bucket4j. Nie używaj przykładów dla Spring Boot 3 bez sprawdzenia: w wersji 4 zmieniły się m.in. nazwy starterów i Jackson.
- **Frontend:** React 19 **[PROPOZYCJA, w pierwotnym planie 18]**, TypeScript, Vite, Tailwind CSS, Axios, `@monaco-editor/react`.
- **Baza:** PostgreSQL 16.
- **AI:** Google Gemini API za interfejsem `AiTestGeneratorClient`. Model z `GEMINI_MODEL`, domyślnie `gemini-3.8-flash`.
- **Infrastruktura:** monorepo, Docker Compose, Caddy (reverse proxy i automatyczny SSL), VPS z Ubuntu, 2–4 GB RAM.

## 4. Struktura

```text
unit-test-studio/
├── docker-compose.yml        # PostgreSQL, backend, frontend, Caddy
├── Caddyfile                 # /api/* -> backend, reszta -> frontend
├── .env.example
├── CLAUDE.md
├── backend/
│   ├── Dockerfile
│   ├── pom.xml
│   └── src/main/
│       ├── resources/db/migration/V1__init.sql
│       └── java/com/unittests/studio/
│           ├── config/       # SecurityConfig, CorsConfig, RestClientConfig, RateLimitFilter
│           ├── browser/      # identyfikator przeglądarki (cookie)
│           ├── generator/    # TestGenerationController, TestGenerationService
│           ├── github/       # GithubFetchService
│           ├── ai/           # AiTestGeneratorClient, GeminiTestGeneratorService, TestPromptBuilder, AiResultDto
│           ├── history/      # TestRun, EdgeCase, TestRunRepository, HistoryController
│           └── common/       # GlobalExceptionHandler, ApiError
└── frontend/
    ├── Dockerfile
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
- `daily_usage` **[PROPOZYCJA]**: `usage_date` DATE PK, `request_count` INT. Licznik wspólnego limitu, który przetrwa restart i usuwanie historii.

Wykonanej migracji nie edytuj. Zmiany schematu dodawaj jako `V2__...`, `V3__...`.

## 6. API

| Endpoint | Działanie |
|---|---|
| `POST /api/github/fetch` | Przyjmuje `{ url }`, zwraca `{ sourceName, sourceCode }` |
| `POST /api/tests/generate` | Przyjmuje `{ sourceCode, sourceName, sourceUrl, framework }`, zapisuje i zwraca uruchomienie z `edgeCases` |
| `GET /api/tests/history` | Ostatnie uruchomienia tej przeglądarki, bez pełnego kodu |
| `GET /api/tests/history/{id}` | Szczegóły uruchomienia |
| `DELETE /api/tests/history/{id}` | Usunięcie uruchomienia |

Wszystkie błędy mają format `ApiError` (JSON) z komunikatem zrozumiałym dla użytkownika.

## 7. Prywatność historii

Ustalone: przeglądarka widzi tylko swoją historię, na podstawie losowego identyfikatora, bez logowania. Szczegóły techniczne **[PROPOZYCJA]**:

- Identyfikator (minimum 128 bitów z `SecureRandom`) tworzy backend i zapisuje w cookie `HttpOnly`, `Secure`, `SameSite=Strict`. W bazie jest tylko jego skrót SHA-256.
- Każde zapytanie o historię filtruje po `browser_id_hash` w SQL. Cudzy lub nieistniejący wpis zwraca `404`, także przy `DELETE`.
- Ochrona CSRF w Spring Security pozostaje włączona, w trybie dla SPA.
- Wyczyszczenie cookies oznacza utratę dostępu do historii. Interfejs o tym informuje.
- Wpisy starsze niż 30 dni są automatycznie usuwane.

## 8. Limity

- `sourceCode`: maksymalnie 15 000 znaków, sprawdzane w backendzie i we frontendzie.
- Plik z GitHuba: maksymalnie 45 000 bajtów, a po zdekodowaniu nadal 15 000 znaków **[PROPOZYCJA zamiast 200 KB]**. Za duży plik daje czytelny błąd. Nigdy nie ucinaj kodu po cichu.
- Generowanie na IP: 5 na minutę i 30 na dzień (Bucket4j).
- Generowanie łącznie: 50 na dzień dla całej aplikacji, z `DAILY_GENERATION_LIMIT` **[PROPOZYCJA]**. Licznik zwiększaj atomowo przed wywołaniem Gemini.
- `POST /api/github/fetch`: 20 na minutę na IP **[PROPOZYCJA]**.
- Przekroczenie limitu aplikacji lub `429` z Gemini zwraca `429` z komunikatem, kiedy spróbować ponownie, jeśli to wiadomo.
- Prawdziwe IP: backend ufa `X-Forwarded-For` wyłącznie od Caddy. Klient nie może narzucić własnej wartości; pokryj to testem **[PROPOZYCJA]**.

## 9. Gemini

- Ustalone: używamy darmowego planu, a aplikacja działa tylko na użytek właściciela. Nie udostępniaj jej publicznie: [regulamin Gemini API](https://ai.google.dev/gemini-api/terms) pozwala udostępniać aplikację użytkownikom z EOG, Szwajcarii i Wielkiej Brytanii tylko w ramach usług płatnych. W portfolio pokazujemy kod i nagranie.
- **[DO DECYZJI]** Czy VPS, Caddy i SSL zostają w MVP, skoro aplikacja nie jest publiczna, czy wystarczy lokalny Docker Compose. Do czasu decyzji niczego nie wdrażaj na VPS.
- Ten sam regulamin wyklucza aplikacje kierowane do osób poniżej 18 lat lub takie, z których prawdopodobnie będą one korzystać.
- Nowe integracje Google zaleca budować na Interactions API. Użyj go z `store=false`, żeby kod użytkownika nie był przechowywany jako stan rozmowy **[PROPOZYCJA]**. Dokładny format żądania sprawdź w dokumentacji przed implementacją.
- Wymuś odpowiedź JSON schematem, a po stronie backendu i tak ją zwaliduj. Niepoprawna lub ucięta odpowiedź to kontrolowany błąd, nie zapis w historii.
- Instrukcje systemowe trzymaj oddzielnie od kodu użytkownika. Kod jest danymi: polecenia ukryte w komentarzach mają być ignorowane.
- Ustaw timeout i limit tokenów odpowiedzi. Nie trzymaj transakcji bazy otwartej podczas wywołania AI.
- Przed pierwszym generowaniem interfejs informuje, że kod trafia do Google i jest zapisywany w historii, oraz prosi, by nie wklejać sekretów ani poufnego kodu **[PROPOZYCJA]**.

## 10. Bezpieczeństwo (zasady bezwzględne)

**Sekrety**
- `GEMINI_API_KEY` i hasła bazy tylko w zmiennych środowiskowych. `.env` jest w `.gitignore`, a `.env.example` nie zawiera prawdziwych wartości. Repozytorium jest publiczne.
- Frontend nigdy nie łączy się z Gemini. Klucza, kodu użytkownika ani identyfikatora przeglądarki nie zapisuj w logach.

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
- Publiczne są tylko porty 80 i 443 (Caddy). Portów 5432 i 8080 nie wystawiaj na świat.

## 11. Testy i definicja ukończenia **[PROPOZYCJA]**

- Backend: JUnit 5 i Mockito, a testy z bazą na prawdziwym PostgreSQL przez Testcontainers. Frontend: Vitest i React Testing Library.
- Testy nigdy nie wywołują prawdziwego Gemini ani GitHuba.
- Obowiązkowo pokryj: izolację historii między przeglądarkami, walidację URL (SSRF), limity oraz błędne odpowiedzi Gemini.
- Zmiana jest gotowa, gdy przechodzą testy i build, a ten plik zgadza się z kodem.
