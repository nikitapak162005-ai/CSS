# Verification record

These commands were executed on Java 21.0.11, Maven 3.9.16, and, for database stages,
real PostgreSQL 17.11 bound to 127.0.0.1:55432. No H2 or mocked database was used.

| Milestone | Command | Result |
|---|---|---|
| lab-1 | mvn -q test | Passed: 29 tests, no failures or skips |
| lab-2 | mvn -q verify | Passed: 39 tests, no failures or skips |
| lab-2 | mvn -q install; mvn -pl app spring-boot:run | Passed: Boot 3.4.5 started and exited normally |
| lab-3-jdbc | mvn -q verify | Passed: 48 unit tests and 9 PostgreSQL integration tests, no failures or skips |
| midterm-extension | mvn -q clean verify | Passed: initial JPA/Flyway verification from fresh test schemas |
| midterm-extension | mvn -q verify | Passed: final 53 unit tests and 11 PostgreSQL integration tests, no failures or skips |
| midterm-extension | java -jar app/target/app-1.0.0-SNAPSHOT.jar | Passed: startup against an empty css3008_app database, both migrations applied before Hibernate validation |
| lab-4 branch | mvn -q clean test | Passed: 75 unit tests, including 15 web slice tests, no failures or skips |
| lab-4 branch | mvn -q clean verify | Passed: 75 unit tests and 22 PostgreSQL integration tests, no failures or skips |
| lab-4 branch | java -jar app/target/app-1.0.0-SNAPSHOT.jar | Passed: default dev profile, both migrations applied to the empty css database, Tomcat on port 8080 |
| lab-5 branch | mvn -q clean verify | Passed: 102 unit tests and 27 PostgreSQL integration tests, no failures or skips |
| lab-5 branch | java -jar app/target/app-1.0.0-SNAPSHOT.jar, then the auth page in a browser | Passed: every step of the marker's path (see Lab 5 evidence) |

Each database test run creates a fresh schema named css3008_test_ followed by a random UUID
without hyphens. Tests delete only rows in that schema. Schemas remain available for inspection.
The environment variables DB_URL, DB_USERNAME, and DB_PASSWORD are required for verify.

The two required database tests assert completed transaction outcomes from outside the tested
transactions: secondStatementRollsBack = 0, secondRequestKeepsTheFirst = 1.

The Lab 3 schema was also applied manually with psql to the dedicated css3008_jdbc database.
Two SQL demonstrations produced genuine PostgreSQL unique violations (SQLSTATE 23505):
an explicit rollback left 0 rows; a failed second transaction left the first committed row.
The manual demonstration row remains in that separate JDBC database.

The Maven wrapper was also executed with .\mvnw.cmd --version. It downloaded and verified
Maven 3.9.16 using the committed SHA-256 checksum.

## Midterm evidence

- A psql query confirmed that css3008_app/public contained 0 tables before application startup.
- Flyway applied V1 and V2; Hibernate 6.6.13.Final initialized successfully with ddl-auto=validate.
- A subsequent psql query showed successful migration history versions 1 and 2 and all six
  purchase_request columns, including cost_center with default UNASSIGNED.
- The separate upgrade test applied V1, inserted a legacy request, then applied V2. The title
  and UUID survived, the new field received UNASSIGNED, and another migrate applied 0 changes.
- V1 and the schema.sql blob at lab-3-jdbc have the same Git object hash:
  7bc6971b123c5ed96110dfcf2888a04fc0e60168.
- The dedicated Lab 3 database still contains the first manually committed demonstration row.
- Application startup sets the English locale; test JVMs start with English language settings,
  including PostgreSQL JDBC diagnostic labels. The local server also uses lc_messages=C.
- Expected unique-violation messages in the transaction tests have SQLSTATE 23505. Mockito emits
  a Java 21 agent-attachment warning; it does not prevent any test from executing.

## Lab 4 evidence (2026-11-28)

curl.exe calls against the running application on the dev profile returned:

- POST PR-19: 201, Location `http://localhost:8080/api/v1/purchase-requests/<uuid>`, status DRAFT.
- GET that UUID: 200 with the same four fields.
- POST blank title with `X-Correlation-Id: demo-42`: 400 VALIDATION, `title must not be blank`,
  correlationId demo-42.
- GET a random UUID: 404 NOT_FOUND. GET `/PR-19`: 400 VALIDATION, `id must be a UUID`.
- POST PR-19 again: 409 DUPLICATE. psql count for PR-19 in the css database: 1.
- `/actuator/health`: 200 `{"status":"UP"}`. `/actuator/info`: 200 with the product name.
  `/actuator/env` and `/actuator/heapdump`: 404.
- `/swagger-ui.html` redirected to the UI. `/v3/api-docs` listed POST 201, 400, 409 and
  GET 200, 400, 404, with schemas CreatePurchaseRequest, PurchaseRequestResponse, ApiError.

springdoc 2.8.17 (named in the lecture) failed context startup on Boot 3.4.5 with
`No more pattern data allowed after {*...} or ** pattern element` inside
`AbstractSwaggerConfigurer.combinePatterns`. springdoc 2.8.8 started and passed all tests.

## Lab 5 evidence (2026-11-28)

The auth page at `http://localhost:8080/` was used in a browser against the running application
on the dev profile:

- Wrong password for aliya: HTTP 401, `UNAUTHENTICATED`, `bad username or password`, a
  correlation id; the form stayed and no token was kept.
- aliya / requester-dev: user aliya, role REQUESTER, 900 seconds; the page text had no token.
- Create request: HTTP 201, status DRAFT.
- Approve as aliya: HTTP 403, `FORBIDDEN`, `not allowed for your role`; the row read again was DRAFT.
- Log out, timur / approver-dev, Approve: HTTP 200, status APPROVED.
- Log out, Read: HTTP 401, `UNAUTHENTICATED`, `valid token required`.
- `localStorage` and `sessionStorage` were empty; the URL stayed `http://localhost:8080/`.
- The application log contained `Purchase request <uuid> approved by timur` and no token or password.
- Without a token: `/swagger-ui.html` 302 to the UI, `/swagger-ui/index.html` 200, `/v3/api-docs` 200,
  `/actuator/health` 200 `{"status":"UP"}`.

The semester repository is [nikitapak162005-ai/CSS](https://github.com/nikitapak162005-ai/CSS).
The REST API was added in Lab 4. At the historical Lab 5 checkpoint there was no Docker image
or real external HTTP adapter. Lab 6 adds those delivery definitions and the budget adapter.
No pull request was created by this implementation.

## Lab 6 verification (2026-12-05)

The working branch is lab-6, based on Claude's lab-5 commit 2be3e37. Static review of the
earlier work is in LABS_4_5_REVIEW.md. The original lab-4 and lab-5 branches remain preserved.

| Executed command | Actual result |
|---|---|
| .\\mvnw.cmd -q test, outside the restricted sandbox | Passed: 133 unit tests |
| .\\mvnw.cmd -q verify, with the prepared PostgreSQL environment | Passed: 133 unit tests and 32 PostgreSQL integration tests; 0 failures, errors, or skips |

The successful local database run used real PostgreSQL 17.11 on 127.0.0.1:55432 and fresh
owned schemas in css3008_midterm. It did not reset the historical Lab 3 or public tables.
PostgreSQL 16 verification is assigned to the GitHub Actions service, not inferred from this run.

The first sandboxed unit-test attempt could not create local sockets (Permission denied:
connect). It was stopped. The successful runs above executed with the required permission;
the socket tests were not mocked or disabled to work around that restriction.

New evidence includes a real one-second HTTP response exceeding a 200ms client timeout,
single POSTs on fast 503/400 responses, proper 429/5xx versus other 4xx mapping, one shared
correlation ID, privacy-safe failure logs, and unchanged DRAFT database state after 503/422.
A successful approval commits; repeating it returns 200 without another budget call.
Anonymous health stays 200; unexposed actuator endpoints now return 404.

### Live application proof

The packaged JAR was started with the dev profile against the existing dedicated css database.
A local BudgetStub in success mode listened on 127.0.0.1:9090. Unique demonstration keys were
used; existing rows were not reset.

- Create: 201. REQUESTER approval: 403. APPROVER approval: 200 with APPROVED persisted.
- Repeated approval: 200. The fixture recorded one budget POST for both attempts.
- The response echoed pr-live-approve as X-Correlation-Id.
- After stopping the fixture, another new draft returned 503 DOWNSTREAM, message
  downstream unavailable, with correlationId pr-live-downstream-offline. GET still showed DRAFT.
- Direct JAR health: 200 UP. env, heapdump, and metrics: 404. Anonymous /api/me: 401.
- The root auth page returned 200 and contained the product name. Browser interactions are
  covered by the historical Lab 5 record; this new live check exercised HTTP endpoints.

### GitHub Actions proof

[Run 47507829049](https://github.com/nikitapak162005-ai/CSS/actions/runs/47507829049)
completed with conclusion success for implementation commit
d9a157886b77f6da552c86ec62782cd65564a3ae. Its verify job and every step succeeded, including
the PostgreSQL 16 service, Temurin 21 setup, and mvn -B -ntp verify. There is no deploy job.

### Docker installation and remaining blocker

The user authorized Docker Desktop installation. Docker Desktop 4.101.0, Docker CLI 29.10.1,
Compose 5.8.1, and WSL 3.0.5 were installed. The official Docker installer checksum and
Docker Inc signature were verified. VirtualMachinePlatform was enabled, but Windows reports
RebootPending and the backend still reports VirtualMachinePlatform not enabled until restart.
No Windows restart was initiated automatically.

Docker build and the actual running-container health/env/heapdump/UID checks are NOT yet
executed. Neither unit tests nor the green Actions run substitutes for that local proof.

After a manual Windows restart, run the machine-local helper:

```powershell
& "$env:USERPROFILE\.codex\tools\css3008\docker-desktop\start-and-check-docker.ps1"
```

Then use the README Docker commands. If Docker is not yet on PATH, its installed executable is
C:/Users/user/AppData/Local/Programs/DockerDesktop/resources/bin/docker.exe. Start the saved
PostgreSQL cluster again after restart. Verify host.docker.internal reaches it, build the image,
run the prod container, and record health200/env404/heapdump404/non-root UID10001 before
claiming full Lab 6 container completion. Do not rewrite V1/V2 or reset the historical database.
