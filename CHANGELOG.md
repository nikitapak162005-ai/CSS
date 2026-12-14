## Rating 2

- REST: POST, GET, 201, 400, 404, 409
- Security: login, two roles (REQUESTER, APPROVER), 401, 403
- Frontend: our page on the server, served by this process at /
- Config: dev and prod, health and info
- Integration: budget check timeout (503, row unchanged), correlation id, one log line
- Delivery: Dockerfile, CI verify, CD to the server, public health 200 at https://purchase-requests-5o9a.onrender.com
- Frozen: bug fixes only until the defense
