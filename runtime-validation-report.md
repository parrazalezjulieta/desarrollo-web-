# Runtime Validation Report

**Generated**: 2026-11-27T21:34:29-06:00  
**Target**: branch `reto12`, project root `U01/inicio`

## Summary

| Step | Status | Exit code | Evidence |
|---|---|---:|---|
| Maven clean/test/package | PASS | 0 | 15 tests, 0 failures, 0 errors, 0 skipped |
| Compose build and startup | PASS | 0 | App started on Java 25; `/actuator/health` returned 200 |
| API examples | PASS | 0 | `scripts/demo-api.ps1`: 201, 200, 400, 404, 409; cleanup 204 |
| Security examples | PASS | 0 | `scripts/demo-security.ps1`: 401 unauthenticated, 403 insufficient role |
| PostgreSQL outage | PASS | 0 | Readiness 503/DOWN; liveness 200/UP; readiness recovered to 200/UP |
| Compose shutdown | PASS | 0 | `docker compose -p reto12 down`; `reto12_datos_academicos` remained |

## Environment and verdict

```text
environment:
  docker: AVAILABLE — docker info succeeded; Docker Compose v2 available
  node: AVAILABLE — v24.16.0
  playwright: NOT REQUIRED — application is a REST API with no browser UI
  infra-tier: PRIMARY(Docker-based) — PostgreSQL via docker compose and Testcontainers
  browser-tier: SKIPPED — no HTML or client-side browser flow
startup: PASS — docker compose -p reto12 up -d; health returned 200; container log reports startup in 20.879 s
integration: PASS — exit_code: 0; passed: 15, failed: 0, skipped: 0; Maven tests include PostgreSQL Testcontainers
e2e: PASS — exit_code: 0; PowerShell HTTP scripts verified create/read/validation/not-found/conflict, authentication/role failures, and database outage/recovery
overall: PASS — all requested behavior was reproducible against a fresh Compose project and its isolated database volume
```

## Toolchain note

The host had Oracle Java 24.0.2 installed, not JDK 21 or JDK 25. `.\mvnw.cmd clean test package` passed on that host with the project's Java 21 release target. The Docker application runtime was Java 25.0.5.1. The guide documents installing JDK 21 or 25; this run does not claim a host-JDK-21 test.

## Reproduction

From the project root, after installing a supported JDK and starting Docker:

```powershell
.\mvnw.cmd clean test package
docker compose -p reto12 build
docker compose -p reto12 up -d
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\demo-api.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\demo-security.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\demo-readiness.ps1
docker compose -p reto12 down
```

The API script generates a unique matricula and removes its test row unless `-KeepData` is specified. The readiness script restarts PostgreSQL in its cleanup path. `down` leaves the named volume intact; do not add `-v` when retaining data.
