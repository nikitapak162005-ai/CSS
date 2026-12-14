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

The working branch is lab-6, based on the lab-5 commit 2be3e37. The original lab-4 and lab-5
branches remain preserved.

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

### Initial Docker installation checkpoint (before the manual restart)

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

At that checkpoint the next step was to use the README Docker commands. If Docker is not yet on PATH, its installed executable is
C:/Users/user/AppData/Local/Programs/DockerDesktop/resources/bin/docker.exe. Start the saved
PostgreSQL cluster again after restart. Verify host.docker.internal reaches it, build the image,
run the prod container, and record health200/env404/heapdump404/non-root UID10001 before
claiming full Lab 6 container completion. Do not rewrite V1/V2 or reset the historical database.

### Completed Docker proof after the manual restart (2026-12-05)

The user restarted Windows. Docker's Linux daemon became ready (29.10.1), and the original
PostgreSQL cluster was started again on 127.0.0.1:55432. No PostgreSQL listen-address or
pg_hba changes were required: Docker Desktop's host forwarding reached the saved cluster.

Executed docker build --progress=plain -t purchase-requests:local . from the repository root.
The multi-stage Maven build and image export both completed successfully. Tests were skipped
only in that image-build stage as permitted by the assignment; the real verify runs remain
recorded above and in Actions.

Image: purchase-requests:local, ID
sha256:1fef857be0aac9783e60dec201b98adebd57dae9d2718552885f1f8271169158.
The final Java runtime reported version 21.0.13.1. The configured image user is app.

Started the image with SPRING_PROFILES_ACTIVE=prod and the README's runtime environment
variables, PostgreSQL URL jdbc:postgresql://host.docker.internal:55432/css, and port mapping
127.0.0.1:8080:8080. Runtime settings were passed through environment variables without
printing sensitive values. No Dockerfile ARG or ENV embeds a production secret; the packaged
JAR still includes the documented classroom-only dev configuration. The log confirmed prod, the noUsers account bean,
PostgreSQL 17.11, Flyway version 2 with valid checksums, and successful Hibernate validation.

Actual HTTP checks used curl.exe --noproxy '*' against the running container:

| Check | Actual result |
|---|---|
| GET /actuator/health | 200, exactly {"status":"UP"} |
| GET /actuator/env | 404, NOT_FOUND error record |
| GET /actuator/heapdump | 404, NOT_FOUND error record |
| GET /actuator/metrics | 404, NOT_FOUND error record |
| docker exec purchase-requests-lab6 id -u | 10001 |
| docker exec purchase-requests-lab6 id | app, non-root |
| Runtime file/command check | /app/app.jar exists; /src and Maven are absent |

Both http://127.0.0.1:8080 and http://localhost:8080 returned health200. A preliminary
PowerShell readiness probe did not observe the response; direct curl checks with explicit
proxy bypass confirmed the real result above. This was a probe issue, not a failed application.

Actions run [47508652033](https://github.com/nikitapak162005-ai/CSS/actions/runs/47508652033)
also completed successfully for documentation checkpoint 6205b0c. Together with the earlier
implementation run, it verifies the Java tests against PostgreSQL16. Local container proof
uses the real host PostgreSQL17.11 and is separately established above.

The Docker restart blocker is resolved. All required Lab 6 verification categories now have
actual evidence. The project remains frozen for bug fixes and defense documentation only.

### Freeze bug fix: test connection pools (2026-12-05)

A later local `mvn -q clean verify` failed in 11 PostgreSQL integration tests with
`FATAL: sorry, too many clients already`. The local cluster allows 40 connections. Each cached
Spring test context kept a default Hikari pool of 10, and the running container held 10 more.
GitHub Actions was not affected because its PostgreSQL 16 service allows more connections.

Fix: Failsafe now sets `spring.datasource.hikari.maximum-pool-size=3` and `minimum-idle=1` for
integration tests only. Application code and runtime configuration are unchanged.

After the fix, with the container still running, `mvn -q clean verify` passed: 133 unit tests
and 32 PostgreSQL integration tests, no failures, errors, or skips. The running container was
checked again: health 200 `{"status":"UP"}`, env/heapdump/metrics 404, `uid=10001(app)`,
profile prod, and no password or secret variable in the image configuration. The container was
then stopped; the image purchase-requests:local remains.

## Final server deployment (2026-12-14)

PR #1, #2, and #3 were merged in order, so `main` (874dcd7) holds Labs 4-6. On Render, a free
PostgreSQL 17.12 database (Frankfurt, expires 2027-01-13) and a free Docker web service were
created. Auto-deploy is off; the first deploy was a manual first build of `main`.

The deploy log showed profiles "dev", "prod", Flyway applying V1 and V2 to the empty database,
Hibernate validation, and Tomcat on Render's port 10000. The service started in about 139 s.

Checks against https://purchase-requests-5o9a.onrender.com:

| Check | Result |
|---|---|
| GET /actuator/health | 200, status UP, no details |
| GET /actuator/env, heapdump, metrics, beans | 404 |
| GET / | 200, our page with the product name |
| GET /swagger-ui/index.html | 200 |
| Login aliya / timur | 200, Bearer tokens |
| Create, read | 201 DRAFT, 200 |
| Same business key, blank title, unknown UUID, key as id | 409, 400, 404, 400 |
| Approve as REQUESTER | 403 FORBIDDEN; row still DRAFT |
| Read without token, wrong password | 401, 401 `bad username or password` |
| Approve as APPROVER (budget check to httpbin.org) | 200 APPROVED |
