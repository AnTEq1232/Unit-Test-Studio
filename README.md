# Unit Test Studio

Aplikacja webowa, która generuje testy jednostkowe i listę przypadków brzegowych dla wklejonego kodu lub pliku z publicznego repozytorium GitHub. Projekt do portfolio, uruchamiany lokalnie.

**Stan:** gotowy jest fundament, czyli baza danych, migracja i szkielet backendu. Interfejsu i generowania testów jeszcze nie ma.

## Wymagania

Java 21, Docker Desktop i Git. Maven nie jest potrzebny, bo projekt zawiera Maven Wrapper.

## Uruchomienie (PowerShell)

1. Skopiuj ustawienia i wpisz własne `POSTGRES_PASSWORD` w pliku `.env`:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Uruchom bazę:

   ```powershell
   docker compose up -d --wait
   ```

3. Uruchom testy i backend (testy wymagają działającego Dockera):

   ```powershell
   cd backend
   .\mvnw.cmd verify
   .\mvnw.cmd spring-boot:run
   ```

Backend działa pod adresem `http://127.0.0.1:8080`. Na razie każde żądanie kończy się kodem `401` lub stroną logowania Spring Security, bo nie ma jeszcze endpointów ani `SecurityConfig`.

Zatrzymanie bazy: `docker compose down` (dane zostają).

## Gdzie co jest

| Ścieżka | Zawartość |
|---|---|
| `CLAUDE.md` | Ustalenia projektu |
| `docker-compose.yml` | Lokalna baza PostgreSQL |
| `.env.example` | Wzór ustawień, bez prawdziwych wartości |
| `backend/pom.xml` | Biblioteki backendu |
| `backend/src/main/java` | Kod aplikacji |
| `backend/src/main/resources/db/migration` | Migracje tworzące tabele |
| `backend/src/test/java` | Testy |
