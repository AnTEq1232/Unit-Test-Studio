# Unit Test Studio

Aplikacja webowa, która generuje testy jednostkowe i listę przypadków brzegowych dla wklejonego kodu lub pliku z publicznego repozytorium GitHub. Projekt do portfolio, uruchamiany lokalnie.

**Stan:** gotowe są baza danych i historia uruchomień w backendzie. Interfejsu i generowania testów jeszcze nie ma, więc historia jest na razie pusta.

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

Backend działa pod adresem `http://127.0.0.1:8080`. Otwórz w przeglądarce:

- `http://127.0.0.1:8080/api/tests/history`: pusta historia, czyli `[]`.
- `http://127.0.0.1:8080/api/tests/history/00000000-0000-0000-0000-000000000000`: czytelny błąd `404`.

Zatrzymanie bazy: `docker compose down` (dane zostają).

## Jak działa historia

Nie ma logowania. Przy pierwszym zapytaniu backend zapisuje w przeglądarce cookie z losowym identyfikatorem, a w bazie trzyma tylko jego skrót SHA-256. Każde zapytanie o historię filtruje po tym skrócie, więc przeglądarka widzi i usuwa tylko własne wpisy. Wyczyszczenie cookies oznacza utratę dostępu do historii, a wpisy starsze niż 30 dni usuwają się same.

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
