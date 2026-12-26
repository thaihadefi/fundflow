# FundFlow

A web application for subscribing to private funds. Investors complete a KYC profile once and offer money to a fund, Compliance reviews both, and the Fund Manager accepts all or part of each offer.

The central rule: **the amount a fund accepts never exceeds its hard cap**, even when several people accept at the same moment on different servers.

## Run everything

Needs Docker.

```bash
docker compose up -d --build
```

| | |
|---|---|
| Application | http://localhost:8088 |
| E-mails it sent | http://localhost:8025 |

Demo accounts, all with the password `demo1234`: `manager@demo.example`, `compliance@demo.example`, `an@demo.example` and `lotus@demo.example` (approved investors), `new@demo.example` (no profile yet). Settings and their defaults are in [.env.example](.env.example).

`docker compose down` stops it; add `-v` to delete the data as well.

## Develop

Needs JDK 25 and Node 24 or newer.

```bash
docker compose up -d db mail
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo
cd frontend && npm install && npm run dev     # http://localhost:5173
```

## Test

```bash
cd backend && ./mvnw test        # needs Docker: runs on a real PostgreSQL
k6 run k6/hard-cap-race.js       # two 80M acceptances at once in a 100M fund
k6 run k6/hard-cap-load.js       # 200 acceptances for 100 places
```

The k6 scripts need the full stack with the demo accounts.

## Structure

One Spring Boot application, one PostgreSQL database, packages by feature. Each feature has a controller (HTTP), a service (rules and transactions) and a repository (SQL). A feature uses another one only through its service.

| Package | Responsibility |
|---|---|
| `fund` | Funds and their capacity. `FundRepository.commit` is the hard-cap guard |
| `investor` | KYC profile, questions and checklist per investor type, review with comments |
| `subscription` | The workflow from offer to acceptance |
| `ledger` | Append-only record of every capacity change |
| `activity` | Timeline of who did what |
| `notification` | E-mails, sent through an outbox |
| `security` | Accounts, login, roles |
