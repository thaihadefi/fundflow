# FundFlow

[![CI](https://github.com/thaihadefi/fundflow/actions/workflows/ci.yml/badge.svg)](https://github.com/thaihadefi/fundflow/actions/workflows/ci.yml)

A web application for subscribing to private funds. Investors complete a KYC profile once and offer money to a fund, Compliance reviews both, and the Fund Manager accepts all or part of each offer.

The central rule: **the amount a fund accepts never exceeds its hard cap**, even when several people accept at the same moment on different servers.

## What each role can do

| Role | |
|---|---|
| Investor | Saves a profile as a draft, uploads KYC documents, sends it for review and answers comments. Offers an amount to a fund, changes it when asked, or withdraws it |
| Compliance | Comments on single answers and documents, approves with a checklist, or rejects. Checks every offer |
| Fund Manager | Opens and closes funds. Accepts all or part of an offer, accepts several at once, voids a mistake, exports a fund to CSV |

A review decision (approve, accept, reject, request changes) names the version it was made for, so a reviewer never approves something that changed while they were reading it.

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

Google sign-in is optional. In [Google Cloud](https://console.cloud.google.com/auth/clients), configure the consent screen and create a Web application OAuth client. Register `http://localhost:8088/api/v1/auth/oauth2/callback/google` for Docker and `http://localhost:5173/api/v1/auth/oauth2/callback/google` for Vite. Set `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` in the Compose environment file or export both before starting the backend locally. Leave either blank to disable Google.

Real e-mail is optional too. Without it, every message stays in the local inbox at http://localhost:8025. Set `GMAIL_USER` and `GMAIL_APP_PASSWORD` (an [app password](https://myaccount.google.com/apppasswords), not the account's own password) to send them on through Gmail as well. Messages to the `.example` demo accounts always stay local.

## Develop

Needs JDK 25 and Node 24 or newer.

```bash
docker compose up -d db mail
(cd backend && APP_URL=http://localhost:5173 ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo)
(cd frontend && npm install && npm run dev)   # in a second terminal: http://localhost:5173
```

## Test

```bash
(cd backend && ./mvnw test)      # needs Docker: runs on a real PostgreSQL
k6 run k6/hard-cap-race.js       # two 80M acceptances at once in a 100M fund
k6 run k6/hard-cap-load.js       # 200 acceptances for 100 places
```

The k6 scripts need the full stack with the demo accounts.

GitHub Actions runs all of these for every pull request, the k6 scripts against two application servers.

## Structure

One Spring Boot application, one PostgreSQL database, packages by feature. A feature has a controller (HTTP) if it can be called from outside, a service (rules and transactions) and a repository (SQL). Features change each other's data only through services. Two of them read another feature's tables directly: `subscription` joins the fund and investor names for its lists, and `notification` looks up the e-mail address.

| Package | Responsibility |
|---|---|
| `fund` | Funds and their capacity. `FundRepository.commit` is the hard-cap guard |
| `investor` | KYC profile, questions and checklist per investor type, review with comments |
| `subscription` | The workflow from offer to acceptance |
| `ledger` | Append-only record of every capacity change |
| `activity` | Timeline of who did what |
| `notification` | E-mails, sent through an outbox |
| `security` | Accounts, login, roles |
