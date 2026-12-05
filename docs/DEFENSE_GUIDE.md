# Semester Defense Guide

Use one or two minutes per stage. Speak simply, show the named files, then demonstrate one
behavior. Historical results are recorded in VERIFICATION.md; they are not a new test run.
Lab 6 Docker and CI outcomes must be demonstrated before claiming they passed.

All submitted documents stay in English. Explanations and practice with the student should
be in Russian, with the English questions and answers below as speaking practice.

## Before the demonstration

Run from the repository root in PowerShell. Start the dedicated local PostgreSQL setup and
load the test environment described in README, then run:

```powershell
.\mvnw.cmd verify
git log --oneline --decorate -8
```

For a web demonstration, use README's dev profile setup and start the application:

```powershell
.\mvnw.cmd install
.\mvnw.cmd -pl app spring-boot:run
```

Open `http://localhost:8080/`. Use the local downstream stub described in README when
demonstrating a successful Lab 6 approval. Keep tokens and real secrets out of screenshots.
Use `git show` to inspect earlier stages without changing the checkout or losing local work.

## Lab 1: identity and status policy

**Say:** "Our product manages purchase requests. A request starts in DRAFT, a manager approves
it, and procurement can order it. We must prevent a purchase from skipping approval.
RequestId wraps a UUID. RequestStatus defines three possible statuses. RequestPolicy accepts
the two forward moves and throws an exception for forbidden moves. Tests repeat the README
table, so the documented rule and the Java behavior stay together."

**Show:** README's four transition rows;
`domain/src/main/java/edu/css3008/purchase/domain/RequestStatus.java`;
`domain/src/main/java/edu/css3008/purchase/domain/RequestPolicy.java`;
`domain/src/test/java/edu/css3008/purchase/domain/RequestPolicyTest.java`.

**Demonstrate:**

```powershell
.\mvnw.cmd -pl domain test
```

**Q: Why use a sealed type?**

A: "It limits the status implementations. Java can check that our switch handles every status."

**Q: What happens when DRAFT skips to ORDERED?**

A: "RequestPolicy throws IllegalStateException because approval is required."

## Lab 2: Spring and business rules

**Say:** "We kept the same domain and added Spring Boot around it. Spring creates RequestService
and injects a RequestRule through its constructor. Configuration builds a chain containing
TransitionRule and BudgetHoldRule. The chain stops when a rule fails. A procurement hold stops
ordering, but it still allows approval. Domain stays plain Java, so its tests need no server."

**Show:** `app/src/main/java/edu/css3008/purchase/config/RequestConfiguration.java`;
`app/src/main/java/edu/css3008/purchase/service/RequestService.java`;
`domain/src/main/java/edu/css3008/purchase/domain/RuleChain.java`;
`domain/src/test/java/edu/css3008/purchase/domain/RuleChainTest.java`.

**Demonstrate:** show the stop-on-first-failure test and the two module POMs.

**Q: Who creates the rule chain?**

A: "A configuration method creates the bean. Spring supplies it to the service constructor."

**Q: Why separate domain and app?**

A: "Business rules can compile and run without Spring or a database. Infrastructure depends
on those rules."

## Lab 3: PostgreSQL, JDBC, and transactions

**Say:** "The original Lab 3 used JDBC, without JPA or Flyway. We wrote the table ourselves and
used SQL placeholders. A UUID identifies the row; a separate unique business key prevents
duplicate requests. Two tests prove different transaction outcomes. Two inserts in one failed
transaction leave zero rows. A failed second registration leaves the first committed row."

**Show the preserved JDBC version:**

```powershell
git show lab-3-jdbc:app/src/main/resources/db/schema.sql
git show lab-3-jdbc:app/src/main/java/edu/css3008/purchase/persistence/RequestJdbc.java
```

Also show `secondStatementRollsBack` and `secondRequestKeepsTheFirst` in
`app/src/test/java/edu/css3008/purchase/persistence/PostgresIntegrationIT.java`.

**Q: Why are the expected counts 0 and 1?**

A: "One transaction rolls back all its writes. A later failed transaction cannot undo an
earlier commit."

**Q: Why is the test itself not Transactional?**

A: "We need to observe the completed service transactions instead of wrapping everything
in one test transaction."

## Midterm: JPA, Hibernate, and Flyway

**Say:** "After verifying JDBC, we added a separate Midterm extension. JPA describes persistence
and Hibernate implements it. RequestEntity maps our existing table. RequestJpa inserts with
persist and flush. Flyway creates and changes the schema before Hibernate validates it.
V1 preserves the original SQL. V2 adds cost_center with UNASSIGNED for existing rows."

**Show:** `app/src/main/java/edu/css3008/purchase/persistence/RequestEntity.java`;
`app/src/main/java/edu/css3008/purchase/persistence/RequestJpa.java`;
both SQL files in `app/src/main/resources/db/migration/`;
`app/src/test/java/edu/css3008/purchase/persistence/FlywayMigrationIT.java`.

**Q: Does flush commit?**

A: "No. It sends pending SQL, so we can translate a duplicate failure before commit."

**Q: Why validate instead of update?**

A: "Flyway owns schema changes. Hibernate checks the mapping without editing the database."

**Q: Why leave an applied migration unchanged?**

A: "Flyway records its checksum. A new change needs a new migration version."

## Lab 4: the REST contract

**Say:** "We exposed one resource with POST and GET. Creation returns 201 and a Location header.
GET reads by UUID. Invalid input is 400, a missing request is 404, and a duplicate business key
is 409. Error bodies contain code, message, and correlationId. JSON records keep database
entities private. YAML profiles hold settings, and actuator reports application health."

**Show:** `app/src/main/java/edu/css3008/purchase/handler/PurchaseRequestController.java`;
`app/src/main/java/edu/css3008/purchase/handler/ApiErrors.java`;
`app/src/main/resources/application-dev.yaml`;
`app/src/test/java/edu/css3008/purchase/handler/PurchaseRequestControllerTest.java`.

**Demonstrate:** open `/swagger-ui.html`. Create a request, read its UUID, submit a blank
title, and repeat the business key. On the current secured version, sign in first.

**Q: Why return a response record instead of RequestEntity?**

A: "The API contract should expose business fields, not persistence details."

**Q: Why is a duplicate 409?**

A: "The request conflicts with an existing business key. The first stored row remains."

## Lab 5: authentication and authorization

**Say:** "REQUESTER can create and read. APPROVER can also approve. Login checks a BCrypt
password and issues a signed HS256 token for 15 minutes. Security validates its signature,
issuer, expiry, and roles. The authenticated username supplies the actor. Our page keeps the
token only in memory and removes it at logout. Production does not include the dev users."

**Show:** `app/src/main/java/edu/css3008/purchase/config/SecurityConfiguration.java`;
`app/src/main/java/edu/css3008/purchase/service/TokenService.java`;
`app/src/main/resources/static/app.js`;
`app/src/test/java/edu/css3008/purchase/service/TokenServiceTest.java`.

**Demonstrate:** open `/`; use dev-only `aliya` / `requester-dev`, create a request, and show
approval 403. Log out, use `timur` / `approver-dev`, and approve with the budget stub available.
After logout, Read returns 401. On Lab 6, a missing budget service instead produces 503.

**Q: What is the difference between 401 and 403?**

A: "401 means no valid identity. 403 means the identity is valid but its role is not allowed."

**Q: Is a JWT encrypted, and does logout revoke it?**

A: "It is signed, not encrypted. Logout drops the local token; a copied token remains valid
until expiry."

## Lab 6: integration and delivery

**Say:** "Approval now requires POST /budget-checks with requestId before the row changes.
Timeout, 429, and server errors return 503; other downstream client errors return 422.
The row stays DRAFT. A repeated successful approval returns APPROVED without another call.
One correlation ID follows the incoming request, security errors, outgoing request, and log.
Docker packages the application; Actions verifies it against PostgreSQL 16."

**Show:** `app/src/main/java/edu/css3008/purchase/service/ApprovalService.java`;
`app/src/main/java/edu/css3008/purchase/client/BudgetApprovalClient.java`;
`app/src/main/java/edu/css3008/purchase/handler/CorrelationFilter.java`;
`Dockerfile`, `.github/workflows/ci.yml`, and `CHANGELOG.md`.

**Demonstrate:** stop the budget stub, approve a new draft, and show 503 with DRAFT unchanged.
Start the stub, approve successfully, then repeat without a second outbound call. Show the
socket tests and a matching correlation header/body. Use README's complete container command:

```powershell
docker build -t purchase-requests:local .
curl.exe -i http://localhost:8080/actuator/health
curl.exe -i http://localhost:8080/actuator/env
```

For the running container, expected results are 200 UP and 404. Show a real green Actions run
only when available. Docker build, container health, and remote CI are not proved by unit tests.

**Q: Why not retry the downstream POST?**

A: "It may already have reserved the budget. Retrying could repeat the side effect."

**Q: Why return 200 for an already approved request?**

A: "The requested result already exists. We return it without checking the budget twice."

**Q: Why does correlation start before security?**

A: "Even a rejected 401 or 403 needs the same ID in its response and logs."
