# Labs 4 and 5 Review

Review date: 2026-12-05. Scope: supplied assignment files, Lectures 6, 7, 9, and 10, and static
inspection of the existing implementation. The original authoring commits are Lab 4
`a7755d4` and Lab 5 `2be3e37`. This document does not claim a fresh successful test run.

The supplied Lab 6 assignment explicitly authorizes integrations, Docker, and CI. The earlier
pre-Midterm restrictions on REST, security, and a frontend do not prohibit the later assignments.
Lectures 11 through 14 were not supplied; the Lab 6 Markdown gives its detailed requirements.

## Lab 4: implemented contract

- Same purchase-request product and domain, with no Spring or Bean Validation inside domain.
- POST `/api/v1/purchase-requests` creates a DRAFT and returns 201 with Location.
- GET by UUID reads through the service and returns a response record, not RequestEntity.
- Request validation covers required text and title length 120. Advice maps invalid input,
  malformed UUID/JSON, missing rows, duplicates, unsupported media, and unexpected failures.
- Errors use `code`, `message`, `correlationId`, without exposing exception classes or traces.
- OpenAPI documents the operations and expected outcomes.
- YAML contains dev/prod settings, bound downstream URL and Duration, validation-only JPA,
  restricted actuator exposure, and default error leak settings.
- Web slices cover HTTP behavior without PostgreSQL. Integration tests retain committed
  duplicate/rollback outcomes and check API and profile behavior against PostgreSQL.

Main evidence files: PurchaseRequestController, CreatePurchaseRequest, PurchaseRequestResponse,
ApiErrors, DownstreamProperties, DownstreamConfiguration, PurchaseRequestControllerTest,
PurchaseRequestApiIT, and DevProfileIT.

The recorded springdoc choice is 2.8.8 with Boot 3.4.5. Earlier verification documents a startup
failure with the lecture's 2.8.17 example. This review did not independently reproduce that
version comparison and does not recommend changing a working dependency solely to match a slide.

## Lab 5: implemented security and page

- REQUESTER and APPROVER follow the documented permissions. The narrow approval matcher comes
  before the broader API matcher; unmatched API requests are denied.
- Login uses BCrypt-backed dev users and returns a Bearer token with 900-second lifetime.
- JWT uses HS256, issuer `purchases`, and a roles claim without ROLE_. The converter adds the
  prefix for Spring authorization. The decoder validates signature, issuer, and time.
- Security is stateless, without form login, Basic authentication, or a user table.
- Secret configuration validates minimum length; production reads an environment variable.
  Production has no dev users and fails authentication rather than shipping classroom accounts.
- Authentication entry point and access-denied handler write the established error record.
- Approval takes the actor from Authentication and uses matching URL and method security.
  It persists DRAFT to APPROVED without deleting the request.
- `/api/me` reads the checked identity. Health, info, springdoc, and static page resources
  have explicit public rules.
- The plain HTML/CSS/JavaScript page supports login, identity, create/read, junior 403,
  senior approval, and logout. Token storage is an in-memory variable, not localStorage,
  a URL, or visible page text.

Main evidence files: SecurityConfiguration, AccountConfiguration, JwtProperties, TokenService,
AuthController, SecurityErrors, ApprovalService, SecurityRulesTest, TokenServiceTest, and
`app/src/main/resources/static/`.

## Corrections and later requirements

| Finding in the inspected history | Required treatment |
|---|---|
| Lab 5 deny-all returns 401 anonymously and 403 with a token for unexposed actuator paths | The integrated Lab 6 must return genuine 404 for env, heapdump, and metrics while exposing only health/info |
| Earlier standalone defense documents are absent from the Lab 4/5 tree | DEFENSE_GUIDE.md supplies a concise explanation and demonstration for every stage |
| Lab 5 rejects an already APPROVED approval as an invalid transition | Lab 6 adds application-level idempotence: return the existing result without another downstream call; preserve the domain transition table |
| The earlier outbound interface is in app/client and has no real adapter | Lab 6 places the port in domain and adds the required budget HTTP adapter |
| Advice and security handlers choose correlation IDs independently | Lab 6 moves selection into a filter before security and makes every consumer read that same ID |

The last three rows are new Lab 6 requirements, not evidence that the earlier lab failed its
original specification. HTTP budgets, Docker, CI, and the freeze likewise belong to Lab 6.

## Historical results and remaining evidence

The existing verification record reports these successful runs on 2026-11-28:

| Historical stage | Unit tests | PostgreSQL integration tests |
|---|---|---|
| Lab 4 | 75 | 22 |
| Lab 5 | 102 | 27 |

These counts are historical. Static inspection cannot establish that the current checkout,
local PostgreSQL, Docker image, browser flow, or remote Actions job works now. Record new
executed commands and outcomes separately in VERIFICATION.md, including any environmental
blocker. A prepared Dockerfile or workflow is not a successful build or a green CI run.

Preserve the historical milestone tags, V1/V2 migration bytes, real PostgreSQL integration
tests, and the student's simple package descriptions. Do not add a second product, new table,
public deployment, or unrelated feature to make the submission appear larger.

## Verification after the audit (2026-12-05)

The integrated Lab 6 verify passed locally with 133 unit tests and 32 PostgreSQL integration
tests, with no failures, errors, or skips. The sensitive Actuator status regression is fixed
and tested as 404. Live HTTP checks preserved create201, requester403, approver200, and the
unchanged draft on an unavailable budget503. GitHub Actions run47507829049 succeeded on
PostgreSQL16. Actual local Docker image/container proof awaits the required Windows restart.
See VERIFICATION.md for the exact evidence and remaining blocker.
