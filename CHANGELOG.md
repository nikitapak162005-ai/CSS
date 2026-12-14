## Rating 2

- REST: create/read purchase requests, 201 with Location, 400, 404, and 409.
- Security: JWT login, REQUESTER and APPROVER roles, 401, 403, and the auth page.
- Configuration: dev/prod profiles, validated secrets, health and info only.
- Integration: one required budget POST, timeout, 503/422, idempotent approval.
- Correlation: one ID in the header, error body, outbound call, and safe logs.
- Delivery: non-root Java 21 Dockerfile and GitHub Actions PostgreSQL 16 verify job.
- Local verification: 133 unit tests and 32 PostgreSQL integration tests passed.
- GitHub Actions verify passed on PostgreSQL 16 for implementation commit d9a1578.
- Local container verified after restart: prod profile, host PostgreSQL, health 200, hidden endpoints 404, UID 10001.
- Frozen: bug fixes only until the defense.
