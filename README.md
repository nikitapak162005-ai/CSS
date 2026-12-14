# Purchase Request Management System

CSS-3008 Corporate Development: one Java 21 project developed through six laboratories
and a Midterm extension. The current version uses Spring Boot 3.4.5, PostgreSQL,
JPA/Hibernate, Flyway, a small REST API (Lab 4), and Spring Security with JWT plus an auth
page (Lab 5). Lab 6 adds the required budget call, correlation IDs, Docker, and CI.
The original JDBC-only Lab 3 is preserved at Git tag `lab-3-jdbc`.

Repository: [nikitapak162005-ai/CSS](https://github.com/nikitapak162005-ai/CSS).

## Product

Employees create purchase requests, managers approve them, and procurement orders approved requests.
The business purpose is to prevent purchases from bypassing approval.

## Core item

A Purchase Request has a UUID identity, a unique human-readable business key such as `PR-19`,
a title, a creation time, and one of three statuses: `DRAFT`, `APPROVED`, `ORDERED`.
`PurchaseRequest.draft` creates a draft and rejects missing required values.

## Status table

| From     | To       | Allowed | Business reason                           |
|----------|----------|---------|-------------------------------------------|
| DRAFT    | APPROVED | true    | A manager approves the request            |
| APPROVED | ORDERED  | true    | An approved request can be ordered        |
| DRAFT    | ORDERED  | false   | A purchase cannot bypass approval         |
| ORDERED  | DRAFT    | false   | An ordered request cannot return to draft |

## Forbidden — why

DRAFT to ORDERED would spend company money before a manager approves it.
ORDERED to DRAFT would erase the meaning of a completed procurement decision.
Only the two forward transitions above are allowed. Repeating or reversing a status is rejected.
A procurement hold also blocks APPROVED to ORDERED; it does not block approval.

## Architecture

```text
purchase-request-management/       Maven parent
  domain/                         Plain Java business logic
    src/main/java/edu/css3008/purchase/domain/
    src/test/java/
  app/                            Spring Boot and infrastructure
    src/main/java/edu/css3008/purchase/
      config/                     Application, beans, security rules, users, yaml properties
      service/                    Rule checks, approval, tokens, transaction boundaries
      dto/                        RegisterRequest input
      client/                     BudgetApprovalClient HTTP adapter
      handler/                    REST controllers, JSON records, error advice, ApprovalHandler
      persistence/                RequestEntity, RequestJpa, status mapper
    src/main/resources/
      application.yaml            Settings shared by every run
      application-dev.yaml        Laptop profile (localhost)
      application-prod.yaml       Production profile (environment variables)
      db/migration/               V1 and V2 SQL
      static/                     The auth page: index.html, app.css, app.js
    src/test/java/                Unit tests and PostgreSQL integration tests
  docs/VERIFICATION.md
```

The packages have the following responsibilities:

- `domain` contains request types, statuses, and business rules.
- `dto` contains the input data for registering a request.
- `client` implements the plain domain ApprovalGateway using HTTP.
- `handler` is the HTTP adapter. It receives JSON, chooses the HTTP status, and turns
  failures into the error body. It also coordinates approval and handles approval errors.
- `config` starts Spring Boot, creates the rule chain, holds the security rules and dev users,
  and reads the downstream and token settings.
- `service` checks and stores status changes, issues tokens, and manages transactions.
- `persistence` maps requests to database rows and saves them.

`app` depends on `domain`. Domain never depends on app, Spring, JDBC, JPA, or Hibernate.
The domain POM has only a test-scoped JUnit dependency. Framework versions are managed by the
Spring Boot parent; dependency management does not add framework libraries to domain.

| Type | Responsibility |
|---|---|
| RequestId | Wrap a UUID and reject null or invalid identifier text |
| RequestStatus | Sealed interface with Draft, Approved, Ordered records |
| RequestPolicy | Return the destination status or reject a forbidden move |
| PurchaseRequest | Immutable request data with required-value validation |
| RequestRule | Small plain Java business-check contract |
| TransitionRule / BudgetHoldRule | Check transitions and the procurement hold |
| RuleChain | Run rules in order and stop at the first exception |
| RequestConfiguration | Assemble the chain with a Spring @Bean |
| RequestService | Receive RequestRule through constructor injection and check a move |
| RegisterRequest | Convert registration input into a validated draft |
| RequestStore | Plain Java persistence port |
| RegistrationService | Register requests, demonstrate rollback, and count requests |
| RequestEntity / RequestStatusMapper | Map the row and translate sealed statuses to/from text |
| RequestJpa | Insert with EntityManager.persist/flush and count with a named JPQL parameter |
| DuplicateRequest | Unchecked domain error retaining the original unique-violation cause |
| ApprovalGateway / ApprovalHandler | Plain domain outbound contract and rule-checked approval handler |
| BudgetApprovalClient | One required budget POST, configured timeout, domain failure mapping |
| CorrelationFilter / CorrelationId | Choose one request ID before security and read it from MDC |
| RequestNotFound | Unchecked domain error for a UUID that is not stored |
| PurchaseRequestController | POST creates, GET reads; chooses 201 and the Location header |
| CreatePurchaseRequest / PurchaseRequestResponse | JSON request and response records; the entity is never on the wire |
| ApiError / ApiErrors | Error record and advice, including required downstream 503 and 422 |
| DownstreamProperties / DownstreamConfiguration | YAML base URL and timeout, observed RestClient and gateway beans |
| TransitionRejected | Domain IllegalStateException thrown when a status rule refuses a move |
| SecurityConfiguration | Filter chain rules, JWT encoder and decoder, roles converter, method security |
| AccountConfiguration | BCrypt PasswordEncoder, the two dev users, AuthenticationManager |
| JwtProperties | `app.jwt` secret (32+ characters), issuer, and lifetime from yaml |
| TokenService | Signs an HS256 token with iss, sub, iat, exp, and roles |
| AuthController | `POST /api/v1/auth/login` and `GET /api/me` |
| ApprovalService | The locked action: `@PreAuthorize` APPROVER, DRAFT to APPROVED, stores the new status |
| SecurityErrors | Writes the error record for 401 and 403 raised by the security filters |

RequestService checks and returns a status. ApprovalService uses it and then stores the new
status. RegistrationService persists new drafts, counts stored requests, and reads one request
by UUID. The application is a web application: it migrates and validates the database, then
serves the auth page, the REST API, and actuator on port 8080.

### What the program is: a modular monolith

- **One program, one database, one deploy.** The application is one Spring Boot JAR with one
  PostgreSQL database (`purchase_request`) and one Docker image.
- **Modules.** `domain` holds the status rules in plain Java and compiles without `spring-web`.
  `app` holds Spring, REST, security, persistence, and the HTTP client. `app` depends on
  `domain`; `domain` depends on nothing.
- **External systems.** PostgreSQL, and the budget service called by `POST /budget-checks`
  before approval. The budget service is not part of this repository.
- **What could become a service later.** The budget check is already behind the `ApprovalGateway`
  port, so it could become its own service without changing the domain. Approval and
  registration share one table and one transaction, so they stay in the monolith.
- The frontend is the static page served by the same process at `/`.

## Technologies

Java 21, Maven, Git, JUnit 5, Mockito, Spring Boot 3.4.5, Spring Web MVC, Bean Validation,
Spring Boot Actuator, Spring Security with the OAuth2 resource server (JWT), springdoc-openapi
2.8.8, Spring Data JPA, Hibernate, Flyway, and PostgreSQL. The auth page is plain HTML, CSS,
and one JavaScript file without libraries. The verified local database is PostgreSQL 17.11. Dependency versions except
springdoc come from Spring Boot. The lecture names springdoc 2.8.17, but that release needs a
newer Spring Framework than Boot 3.4.5 provides and fails at startup; 2.8.8 matches Boot 3.4.5.

## REST API (Lab 4)

| Call | Result |
|---|---|
| `POST /api/v1/purchase-requests` with `{"businessKey":"PR-19","title":"Monitors for room 3"}` | 201, `Location` is the GET URL, body is id, businessKey, status DRAFT, title |
| same POST, blank or missing title or business key, or title longer than 120 | 400 `VALIDATION`, the message names the field |
| body is not JSON | 400 `VALIDATION`, `body must be JSON` |
| wrong `Content-Type` | 415 `UNSUPPORTED` |
| same business key again | 409 `DUPLICATE`; the first row stays, count is 1 |
| `GET /api/v1/purchase-requests/{id}` with a stored UUID | 200 and the same fields |
| GET with a UUID that is not stored | 404 `NOT_FOUND` |
| GET with a business key instead of a UUID | 400 `VALIDATION`, `id must be a UUID` |
| any unmapped failure | 500 `INTERNAL`, `unexpected error`; the exception is only in the log |

Every failure body has exactly `code`, `message`, and `correlationId`. If the caller sends
`X-Correlation-Id`, the body repeats it; otherwise a new id is created. The path id is the UUID
from RequestId. The business key stays in the body. GET only reads; it never registers or moves.
There is no PUT, PATCH, DELETE, or list endpoint. Since Lab 5 every call above needs a token.

The contract is visible at `/swagger-ui.html` and `/v3/api-docs`: create lists 201, 400, and 409;
get lists 200, 400, and 404. The schemas are CreatePurchaseRequest, PurchaseRequestResponse,
and ApiError. The JPA entity is not a schema.

## Configuration, profiles, and actuator (Lab 4)

- `application.yaml` holds shared settings: Flyway, `ddl-auto: validate`, `open-in-view: false`,
  the error settings that keep stack traces and exception text out of responses, and actuator
  exposure. It has no password. `spring.profiles.default: dev` selects the laptop profile.
- `application-dev.yaml` uses PostgreSQL on localhost (this workstation's port 55432), database
  `css`, user `css`, password `css` (the classroom default, not a real secret), and the downstream
  base URL `http://localhost:9090` with a `2s` timeout.
- `application-prod.yaml` reads `CSS_DB_URL`, `CSS_DB_USER`, `CSS_DB_PASSWORD`,
  `CSS_JWT_SECRET`, and `APP_DOWNSTREAM_BASEURL`. No default secret.
- `DownstreamProperties` binds `app.downstream.base-url` and `app.downstream.timeout` with
  `@ConfigurationProperties`. The timeout is a Duration. DownstreamConfiguration uses them to
  build the HTTP client for the approval port. Lab 6 uses it for POST /budget-checks.
- Java sources contain no `jdbc:postgresql` or `http://` text. A test checks this.
- Actuator exposes only `health` and `info`. Health shows only `{"status":"UP"}`. Info shows the
  product name. `env`, `beans`, `heapdump`, `shutdown`, `configprops`, and `metrics` are not
  exposed and return 404, including without a token.

## Security (Lab 5)

### Rules table

Junior role: `REQUESTER`. Senior role: `APPROVER`. The locked action is approval, the expensive
move from the status table (DRAFT to APPROVED).

| Action | REQUESTER | APPROVER | No token |
|---|---|---|---|
| `POST /api/v1/auth/login` | anyone | anyone | allowed |
| Create and read: `POST /api/v1/purchase-requests`, `GET /api/v1/purchase-requests/{id}` | yes | yes | 401 |
| Locked action: `POST /api/v1/purchase-requests/{id}/approve` | 403 | yes | 401 |
| `GET /api/me` | yes | yes | 401 |
| `GET /actuator/health` and `GET /actuator/info` | anyone | anyone | allowed |
| Unexposed actuator paths: env, beans, heapdump, shutdown, configprops, metrics | 404 | 404 | 404 |
| The auth page: `/`, `/index.html`, `/app.css`, `/app.js` | anyone | anyone | allowed |
| springdoc: `/swagger-ui.html`, `/swagger-ui/**`, `/v3/api-docs/**` | anyone | anyone | allowed |
| Anything else | 403 | 403 | 401 |

The filter chain in SecurityConfiguration lists the same rows in this order. The approve rule is
above the wide `/api/v1/**` rule; the last rule is `anyRequest().denyAll()`. CSRF is off, sessions
are STATELESS, and form login and HTTP Basic are disabled. The credential is `Authorization: Bearer`.

### Login and tokens

- `POST /api/v1/auth/login` with `{"username":"...","password":"..."}` returns `accessToken`,
  `tokenType` `Bearer`, and `expiresIn` `900`.
- The token is HS256, issuer `purchases`, lifetime 15 minutes. It carries `iss`, `sub`, `iat`,
  `exp`, and `roles` such as `["APPROVER"]` (without the `ROLE_` prefix). No password or personal
  data is inside. A token from another issuer, with another signature, or expired is 401.
- Wrong username and wrong password both return 401 `UNAUTHENTICATED`, `bad username or password`.
  A blank field is 400 `VALIDATION`.
- A missing or bad token on an API call is 401 `UNAUTHENTICATED`, `valid token required`.
  The wrong role is 403 `FORBIDDEN`, `not allowed for your role`. Both use the Lab 4 error record
  and repeat `X-Correlation-Id`.
- `GET /api/me` returns the username and authorities from the checked token.

### The locked action

`POST /api/v1/purchase-requests/{id}/approve` moves a DRAFT request to APPROVED and stores it.
The approver is `Authentication.getName()` from the token; any JSON body is ignored. The URL
rule and `@PreAuthorize("hasRole('APPROVER')")` on `ApprovalService.approve` require the same
role. A REQUESTER gets 403 and the service is never called. Lab 6 checks the budget before the
status changes. Repeating an already successful approval returns 200 with APPROVED and makes
no second budget call. Other forbidden moves still return 409 INVALID_TRANSITION. The domain
policy itself continues to reject same-status transitions; idempotence is handled by the service.
The log line names the approver and never prints the token.

### Users and the secret

- Dev users exist only on the `dev` profile, in an `InMemoryUserDetailsManager`. Passwords are
  BCrypt hashes from `PasswordEncoderFactories.createDelegatingPasswordEncoder()`. No user table.

  | Username | Password (dev only) | Role |
  |---|---|---|
  | `aliya` | `requester-dev` | REQUESTER |
  | `timur` | `approver-dev` | APPROVER |

- Other profiles have no users, so every login there is 401.
- `app.jwt.secret` is in `application-dev.yaml` (a classroom value of 32+ characters) and
  `${CSS_JWT_SECRET}` in `application-prod.yaml`. `application.yaml` has only the issuer and
  lifetime. A secret shorter than 32 characters stops the startup. Java sources contain no secret.

### The auth page

`http://localhost:8080/` is served by the same Spring Boot process from `src/main/resources/static/`.
It is plain HTML, CSS, and one script, so no CORS configuration is needed.

- It shows the product name, the two roles, and the two dev users before login.
- The login form posts JSON to `/api/v1/auth/login`. A wrong password shows the 401 code, message,
  and correlation id, and keeps no token.
- After login the token stays in a JavaScript variable only: not in the URL, `localStorage`, or the
  page text. The page shows the username and role from `GET /api/me` and the 15-minute lifetime.
- "Create request" and "Read" are the allowed calls. They show the HTTP status and status token.
- "Approve" is the locked action. As REQUESTER the page shows 403 `FORBIDDEN` and reads the row
  again to show that it is still DRAFT. As APPROVER it shows 200 and `APPROVED`.
- "Log out" drops the token and shows the form. The next call from the page is 401.
- Every call sends `X-Correlation-Id`; failures show `code`, `message`, and `correlationId`.

## PostgreSQL and running on this workstation

Portable tools and an isolated PostgreSQL cluster are installed outside the repository at
`$env:USERPROFILE\.codex\tools\css3008`. PostgreSQL listens only on `127.0.0.1:55432`.
Its generated password is outside Git and is loaded without printing it.

Run from the repository root in PowerShell:

```powershell
& "$env:USERPROFILE\.codex\tools\css3008\start-postgres.ps1"
. "$env:USERPROFILE\.codex\tools\css3008\env.ps1" -Database css3008_midterm
.\mvnw.cmd -q verify
java -jar app/target/app-1.0.0-SNAPSHOT.jar
```

Integration tests use `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` from the environment script.
The application itself uses the `dev` profile: database `css`, user `css`, password `css` on
localhost:55432. The first startup applies both migrations to `css`. Later startups validate
migration checksums and the entity mapping. The server listens on `http://localhost:8080` until
you press Ctrl+C. The Maven plugin alternative is `.\mvnw.cmd spring-boot:run` from the
repository root: the parent and domain modules skip the run goal, and only `app` starts.

The local `css` role and database were created once from an administrator psql session:

```sql
CREATE ROLE css LOGIN PASSWORD 'css';
CREATE DATABASE css OWNER css;
```

Open `http://localhost:8080/` in a browser for the auth page, or `/swagger-ui.html` for the API
documentation. To try the API from a second PowerShell window (use `curl.exe`, not the
PowerShell `curl` alias), log in first and send the token:

```powershell
$login = Invoke-RestMethod -Method Post http://localhost:8080/api/v1/auth/login -ContentType 'application/json' -Body '{"username":"aliya","password":"requester-dev"}'
$auth = "Authorization: Bearer $($login.accessToken)"
'{"businessKey":"PR-19","title":"Monitors for room 3"}' | Set-Content body.json -Encoding ascii
curl.exe -i -X POST http://localhost:8080/api/v1/purchase-requests -H $auth -H "Content-Type: application/json" --data-binary "@body.json"
curl.exe -i http://localhost:8080/api/v1/purchase-requests/00000000-0000-0000-0000-000000000099 -H $auth
curl.exe -i http://localhost:8080/actuator/health
```
You can substitute `mvn` for `.\mvnw.cmd` after the environment script adds Maven to PATH.
On Unix, use `sh ./mvnw`. The wrapper downloads Maven 3.9.16 and checks its SHA-256 checksum.

To stop the local database:

```powershell
& "$env:USERPROFILE\.codex\tools\css3008\stop-postgres.ps1"
```

### Another workstation

Install Java 21 and PostgreSQL. The included Maven wrapper supplies Maven. Create a dedicated
local role and empty database from an administrator psql session:

```sql
CREATE ROLE css3008 LOGIN;
\password css3008
CREATE DATABASE css3008_midterm OWNER css3008;
```

`\password` prompts for a password instead of placing it in a script. Set these in PowerShell:

```powershell
$env:DB_URL = 'jdbc:postgresql://127.0.0.1:5432/css3008_midterm'
$env:DB_USERNAME = 'css3008'
$env:DB_PASSWORD = (Get-Credential -UserName css3008).GetNetworkCredential().Password
.\mvnw.cmd -q verify
```

To run the application there, create the classroom `css` role and database shown above. If
PostgreSQL uses the standard port, override only the dev URL for that shell:

```powershell
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5432/css'
java -jar app/target/app-1.0.0-SNAPSHOT.jar
```

The database owner needs permission to create schemas for integration tests. Do not point this
setup at an existing Lab 3 or shared database. The prepared Lab 3 database remains separate.
Direct JAR runs do not need Docker. The Lab 6 container demonstration requires Docker.

## Database schema and migrations

| Column | PostgreSQL type | Constraint or default |
|---|---|---|
| id | UUID | PRIMARY KEY, supplied by RequestId |
| business_key | TEXT | NOT NULL, UNIQUE, nonblank |
| status | TEXT | NOT NULL, CHECK DRAFT / APPROVED / ORDERED |
| title | TEXT | NOT NULL, nonblank |
| created_at | TIMESTAMPTZ | NOT NULL, DEFAULT now() |
| cost_center | TEXT | NOT NULL, DEFAULT 'UNASSIGNED' |

`V1__create_purchase_request.sql` is the unchanged original Lab 3 table creation SQL.
`V2__add_cost_center.sql` adds procurement metadata with a safe default for existing rows.
RequestEntity maps that column; newly mapped requests use UNASSIGNED as their initial value.
The domain creation timestamp is persisted; the SQL default also supports direct SQL inserts.

Flyway is the only active schema initializer. Basic SQL initialization is disabled.
Spring Boot runs Flyway before Hibernate validation. `application.yaml` explicitly sets:

```yaml
spring:
  sql.init.mode: never
  jpa:
    open-in-view: false
    hibernate.ddl-auto: validate
  flyway:
    baseline-on-migrate: false
    out-of-order: false
    clean-disabled: true
    validate-migration-naming: true
```

Hibernate validates mapped tables and column types; it does not create or repair the schema.
Tests separately verify CHECK, UNIQUE, NOT NULL, defaults, and Flyway history.
Never edit an applied versioned migration. Add the next version so checksums and history remain
consistent. No Flyway clean or shared database reset is used.

The status CHECK validates stored values. RequestPolicy enforces transition history in Java;
a CHECK listing three values cannot enforce the previous status of a row.

## Tests and transaction outcomes

```powershell
mvn -q test
mvn -q verify
```

`test` runs domain and application unit tests without a database. `verify` additionally runs
real PostgreSQL tests through Maven Failsafe. It requires DB_URL, DB_USERNAME, and DB_PASSWORD;
missing settings fail the build with an explanation. Integration tests are never silently skipped.

Each run creates fresh schemas named `css3008_test_` followed by a random UUID without hyphens.
The test checks ownership by schema name before `DELETE FROM purchase_request`. It preserves
schema objects and flyway_schema_history, and leaves its schemas available for inspection.
It never drops tables or resets public. The Flyway upgrade test has its own fresh schema.

- `secondStatementRollsBack`: insertTwice inserts different UUIDs with the same key in one
  transaction. The second INSERT violates UNIQUE. DuplicateRequest escapes and both inserts
  roll back. The committed count is **0**.
- `secondRequestKeepsTheFirst`: each register call has its own transaction through Spring's
  service proxy. The first commits. The duplicate second call rolls back only itself.
  The committed count is **1**, and the first UUID remains.

The count-verification tests are not annotated with @Transactional. JPA flush forces the
constraint failure to occur inside the exception-translation boundary. Only SQLSTATE 23505
becomes DuplicateRequest; other persistence failures remain visible.

The four README rows remain in @CsvSource. Other tests cover domain invariants, rule ordering,
stop-on-failure, Spring wiring, status mapping, real schema constraints, UUID and timestamp
round trips, SQL parameter binding, and migration history. The V1-to-V2 upgrade test inserts
an existing row before V2 and proves that its data survives with the new default.

ApprovalHandler tests use real business rules and a mocked domain ApprovalGateway. The real
BudgetApprovalClient adapter is tested separately using local HTTP sockets. Transport failures
are translated into domain exceptions at the HTTP boundary.

Lab 4 adds these tests:

- `PurchaseRequestControllerTest` is a `@WebMvcTest` slice. It mocks RegistrationService and
  starts no database or HTTP server. It locks 201 with Location, the five POST bodies from the
  assignment, 404, 409, a business key in the path (400), a body that is not JSON (400),
  a wrong content type (415), an unexpected failure (500 with no internal text), and the
  `X-Correlation-Id` echo. For each 400 it verifies that the service was not called.
  Since Lab 5 it sends a REQUESTER token and also checks that a call without a token is 401.
- `PurchaseRequestApiIT` runs the whole application against PostgreSQL with real logins and real
  signed tokens. A second POST of PR-19 is 409, and the count for PR-19 is still 1 with the
  first UUID. It also checks the approval rows, login, `/api/me`, actuator, the auth page files,
  and the OpenAPI document.
- `DevProfileIT` loads the dev profile and reads base URL `http://localhost:9090` and timeout
  2 seconds. It opens no socket to port 9090.
- `DownstreamPropertiesTest` binds other values to prove that nothing is hardcoded, and shows
  that startup fails without a base URL.
- `SourceRulesTest` searches main Java sources: no connection URLs anywhere, and no Spring,
  `ResponseEntity`, `HttpStatus`, `jakarta.validation`, or JPA text in domain. Since Lab 5 it
  also checks that no Java file contains the dev token secret or `{noop}`.

Lab 5 adds these tests:

- `SecurityRulesTest` is a `@WebMvcTest` slice that imports the real SecurityConfiguration, mocks
  the services and the `JwtDecoder`, and uses `jwt()` test tokens. It locks: no token is 401
  `UNAUTHENTICATED` and the service is not called; a bad token is 401; REQUESTER on approve is 403
  `FORBIDDEN` and the service is not called; APPROVER on approve succeeds with the actor from the
  token; health is 200 without a token; `/api/me` returns the token's user; login returns
  `Bearer` and 900; a bad login is one 401 message; a blank password is 400.
- `TokenServiceTest` starts no web layer. It signs a token with a 32+ byte test secret and decodes
  it: subject, `roles` without `ROLE_`, issuer, HS256, and a future 15-minute expiry. Tokens from
  another issuer or another secret are rejected.
- `ApprovalServiceTest` checks `@PreAuthorize` on the real service: REQUESTER and anonymous calls
  are refused before the store is touched; the budget check precedes the status update; a
  repeated approval skips the downstream; unavailable or rejected checks store no new status.
- `JwtPropertiesTest` shows that a short or missing secret stops the startup.

See `docs/VERIFICATION.md` for actual executed commands and results.

## Development history

| Git tag | Completed stage |
|---|---|
| lab-1 | Plain Java 21 domain and 29 passing tests; no Spring or database |
| lab-2 | Spring Boot, constructor injection, SOLID rules and 39 passing tests; no database |
| lab-3-jdbc | Manual schema.sql, Spring JDBC, mocked port, PostgreSQL transactions |
| midterm-extension | JPA/Hibernate and Flyway V1/V2 after the verified JDBC stage |
| (branch lab-4) | REST POST/GET, error record, springdoc, yaml profiles, actuator health |
| (branch lab-5) | JWT login, roles, the locked approve action, 401/403 error records, auth page |
| (branch lab-6) | Required budget HTTP call, correlation, Docker image definition, CI verification |

The original Lab 3 assignment explicitly forbids JPA and Flyway. Lectures 6 and 7 introduce
them later. This repository preserves the JDBC milestone and labels ORM/migrations as the
Midterm extension. It does not claim that the original assignment required them.

Supplied assignment files, slides, and screenshots remain local course reference materials
and are excluded from Git. Build outputs, IDE files, credentials, and local database data are
also excluded.

## Midterm demonstration

1. Explain the product and the four status rows.
2. Show RequestPolicy, RequestRule, RuleChain, and constructor injection.
3. Run `mvn -q verify` with the test database environment and explain counts 0 and 1.
4. Show RequestEntity, RequestJpa.persist/flush, and the two migrations.
5. Run the application, then inspect its dev database (`css`, password `css`):

```powershell
. "$env:USERPROFILE\.codex\tools\css3008\env.ps1"
$env:PGUSER = 'css'; $env:PGPASSWORD = 'css'; $env:PGDATABASE = 'css'
psql -X -c 'SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank'
psql -X -c '\d purchase_request'
git log --oneline --decorate
git show lab-3-jdbc:app/src/main/resources/db/schema.sql
git show lab-3-jdbc:app/src/main/java/edu/css3008/purchase/persistence/RequestJdbc.java
```

To run the historical JDBC version, use a clean working tree, `git switch --detach lab-3-jdbc`,
load the css3008_jdbc environment, and run verify. Its database already has the manually applied
schema. Return with `git switch main`. Merely inspecting git show does not change the checkout.

## Lab 4 demonstration

1. Start PostgreSQL, run `.\mvnw.cmd -q verify`, then `java -jar app/target/app-1.0.0-SNAPSHOT.jar`.
   The log says `No active profile set, falling back to 1 default profile: "dev"`.
2. Run the login and `curl.exe` calls from the running section: 201, then 404 for a random UUID.
3. POST PR-19 again: 409 `DUPLICATE`. In psql, `SELECT count(*) FROM purchase_request
   WHERE business_key = 'PR-19'` is still 1.
4. POST a blank title with `-H "X-Correlation-Id: demo-42"`: 400 names the field and repeats demo-42.
5. Open `/swagger-ui.html`: create shows 201, 400, 409; get shows 200, 400, 404.
6. `/actuator/health` is `{"status":"UP"}`; `/actuator/env` is closed.
7. Show `PurchaseRequestControllerTest`, `ApiErrors`, and the three yaml files.

## Lab 5 demonstration

Start the application on the dev profile and open `http://localhost:8080/`.

| Step in the browser | Result on the page |
|---|---|
| Open `/` | The product page with both roles and the dev users, not a Spring login |
| Log in as `aliya` with a wrong password | 401 `UNAUTHENTICATED`, `bad username or password`; the form stays |
| Log in as `aliya` / `requester-dev` | User aliya, role REQUESTER, 900 seconds; no raw token |
| Create request | 201, status DRAFT, the id fills the request field |
| Approve | 403 `FORBIDDEN`; the row is read again and is still DRAFT |
| Log out, log in as `timur` / `approver-dev`, Approve | 200, status APPROVED |
| Log out, Read | 401 `UNAUTHENTICATED`, `valid token required` |

Then show the rules table above, SecurityConfiguration (rule order), ApprovalService
(`@PreAuthorize`), TokenService, and `SecurityRulesTest`.

## Reference documentation

- [Spring Boot database initialization](https://docs.spring.io/spring-boot/3.4/how-to/data-initialization.html)
- [Spring transaction rollback](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/rolling-back.html)
- [PostgreSQL Windows binaries](https://www.postgresql.org/download/windows/)

## Downstream (Lab 6)

Approval requires **POST /budget-checks** before the status changes. Its JSON is
`{"requestId":"<UUID>"}`; it does not contain the title, password, or caller's JWT.
The base URL and the single timeout come from `app.downstream`. The dev timeout stays **2s**.
Both connect and read timeouts use that Duration.

| Budget result | API result | Stored row |
|---|---|---|
| 2xx | 200, APPROVED | DRAFT becomes APPROVED |
| Timeout, connection refused, 429, or 5xx | 503, DOWNSTREAM, downstream unavailable | Stays DRAFT |
| Other 4xx | 422, DOWNSTREAM_REJECTED, downstream rejected the request | Stays DRAFT |
| Request is already APPROVED | 200, APPROVED; no second POST | Stays APPROVED |

The POST is attempted once. There is **no read to retry**: this integration has no outbound GET.
The application does not pretend that an unavailable budget system approved a purchase.

CorrelationFilter runs before Spring Security. It preserves a nonblank, whitespace-free
X-Correlation-Id of at most 64 characters, or generates one UUID. The same value appears in
the response header, error body, outbound request, MDC, and a log line. Advice and security
handlers read the chosen ID rather than generating another one. MDC is cleaned after the request.

The two shipped diagnostic signals are **logs** and **metrics**. Boot's injected
RestClient.Builder supplies in-process HTTP observations. Only health and info are exposed;
GET /actuator/metrics remains 404. Logs contain correlationId and request/actor identifiers,
not titles, passwords, personal records, or bearer tokens.

### Local budget fixture for demonstrations

This is a local testing fixture, not another production application or a real financial check.
In a separate PowerShell window, from the project root:

~~~powershell
java scripts/BudgetStub.java success
~~~

Run the application using the PostgreSQL setup above, open http://localhost:8080/, and use
the two dev users. A valid budget response permits the APPROVER to approve a draft.

Stop the fixture with Ctrl+C and restart with another mode:

~~~powershell
java scripts/BudgetStub.java unavailable
java scripts/BudgetStub.java rejected
java scripts/BudgetStub.java timeout
~~~

Run one mode at a time. They return 503, return 400, or delay three seconds respectively.
Use a new DRAFT request for each failure demonstration. A repeated APPROVED request returns
200 without another budget call, even when the fixture is stopped.

### Lab 6 verification

- BudgetApprovalClientTest uses a real JDK HttpServer with no Spring or database. The timeout
  test delays one second and uses a 200ms client. Fast 503 and 400 responses prove one POST.
- CorrelationFilterTest uses the real security filters and checks given/replaced/generated
  IDs, 401, 403, success, safe 500, and the exact 503/422 error records.
- BudgetApprovalApiIT combines real signed tokens, PostgreSQL, and a real local downstream.
  It proves the unchanged DRAFT on 503/422, correlation propagation, safe logging, successful
  commit, no duplicate downstream call, and refusal before the budget call for REQUESTER.
- All earlier status, JDBC-era rollback, migration, REST, JWT, and role behavior remains tested.

See docs/VERIFICATION.md for actual results.

## Docker and CI (Lab 6)

Build locally:

~~~powershell
docker build -t purchase-requests:local .
~~~

The multi-stage image builds with Maven and runs only the packaged JAR on a Java 21 JRE.
The runtime user is app (UID 10001). The Dockerfile copies explicit module files, never
COPY . ., and has no secret ARG or ENV. Tests are skipped only during the image build;
the separate CI verify job executes them.

For the prepared host PostgreSQL on this workstation, set the runtime values in PowerShell.
The password below is the explicitly allowed classroom css password, not a production credential.
The JWT secret is the classroom dev value loaded from YAML without printing it.

~~~powershell
$env:CSS_DB_URL = 'jdbc:postgresql://host.docker.internal:55432/css'
$env:CSS_DB_USER = 'css'
$env:CSS_DB_PASSWORD = 'css'
$env:CSS_JWT_SECRET = ((Get-Content app/src/main/resources/application-dev.yaml | Select-String '^    secret:').Line -replace '^    secret:\s*', '').Trim()
$env:APP_DOWNSTREAM_BASEURL = 'http://host.docker.internal:9090'

docker run --rm --name purchase-requests-lab6 -p 127.0.0.1:8080:8080 -e SPRING_PROFILES_ACTIVE=prod -e CSS_DB_URL -e CSS_DB_USER -e CSS_DB_PASSWORD -e CSS_JWT_SECRET -e APP_DOWNSTREAM_BASEURL purchase-requests:local
~~~

The environment variable names match the existing production profile. Container localhost is
not the host: the database URL uses host.docker.internal. The host database must be reachable
from Docker; it remains separate from the application image. No public hosting is involved.

In another terminal, verify the running container:

~~~powershell
curl.exe -i http://localhost:8080/actuator/health
curl.exe -i http://localhost:8080/actuator/env
curl.exe -i http://localhost:8080/actuator/heapdump
docker exec purchase-requests-lab6 id -u
~~~

Required outcomes: health 200 with {"status":"UP"}, env/heapdump 404, UID 10001.
The production profile includes no dev users, so its login endpoint rejects the classroom users.
Use the dev application for the interactive auth-page demonstration.

GitHub Actions runs on every push and pull request with PostgreSQL 16, Temurin 21, and
`mvn -B -ntp verify`. The disposable runner credentials are css/css. DB_URL, DB_USERNAME, and
DB_PASSWORD are supplied for the mandatory integration tests; no production database is used.
There is no deploy job and no image push. Actual CI and container proof are recorded in
docs/VERIFICATION.md after execution; creating a workflow is not itself a green run.

Verified green run: [Lab 6 verify on PostgreSQL 16](https://github.com/nikitapak162005-ai/CSS/actions/runs/47508652033)
for commit 6205b0c. All workflow steps completed successfully. The earlier implementation run
for d9a1578 also passed.

### Local container checkpoint (2026-12-05)

After the required Windows restart, Docker's Linux engine started successfully. The image
purchase-requests:local was built from the root Dockerfile and run with the prod profile,
using PostgreSQL on the host through host.docker.internal:55432/css.

The actual running container returned health 200 with {"status":"UP"}; env, heapdump, and
metrics returned 404. Its process user was app, UID 10001. The runtime contained the JAR,
without Maven or the source tree. Flyway validated both migrations, then Hibernate validated
the mapping. Host PostgreSQL stayed bound to localhost; no database or access rule was reset.

To start and check Docker on this workstation, use the machine-local helper:

~~~powershell
& "$env:USERPROFILE\.codex\tools\css3008\docker-desktop\start-and-check-docker.ps1"
~~~

Then follow the build/run commands above. Full recorded results are in docs/VERIFICATION.md.

## Server deployment (final)

- **Public URL (API and frontend):** https://purchase-requests-5o9a.onrender.com
- **Health:** https://purchase-requests-5o9a.onrender.com/actuator/health
- **Database:** Render free PostgreSQL 17, created **2026-12-14**, expires **2027-01-13**.
  Recreate it before that date if the defense is later.

The final defense runs on Render: one Docker web service built from the root Dockerfile and one
free PostgreSQL database. Auto-deploy on Render is off. The only deploy is the `deploy` job in
`.github/workflows/ci.yml`: it runs after a green `verify`, only on a push to `main`, and calls
the Render deploy hook stored in the GitHub secret `RENDER_DEPLOY_HOOK`. A pull request and a red
`main` never deploy.

Render environment variables (git holds the names only; values live in the Render dashboard):

| Name | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `dev,prod` |
| `CSS_DB_URL` | `jdbc:postgresql://<internal host>:5432/<database>` (no password in the URL) |
| `CSS_DB_USER` | the Render database user |
| `CSS_DB_PASSWORD` | the Render database password (not the classroom `css`) |
| `CSS_JWT_SECRET` | 32+ random characters |
| `APP_DOWNSTREAM_BASEURL` | `https://httpbin.org/anything` |

`PORT` is set by Render; `server.port` is `${PORT:8080}`.

Why `dev,prod`: `prod` is listed last, so it overrides every dev setting (datasource, JWT secret,
downstream URL). The only thing `dev` adds is the two classroom users (`@Profile("dev")`, BCrypt
hashes), so the defense can log in on the server. There is still no user table.

Why httpbin: the server has no budget service. `https://httpbin.org/anything` answers 200 to
`POST /budget-checks`, so the APPROVER can approve on the server. Only the request UUID is sent.
The required-call behavior (503 and 422, row unchanged) is proved by the tests and the local
budget fixture.

Health check path on Render: `/actuator/health`. A free service sleeps after 15 minutes without
requests; open the URL about a minute before presenting. Free PostgreSQL expires 30 days after
creation.
