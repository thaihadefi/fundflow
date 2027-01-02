# FundFlow

[![CI](https://github.com/thaihadefi/fundflow/actions/workflows/ci.yml/badge.svg)](https://github.com/thaihadefi/fundflow/actions/workflows/ci.yml)

**A web application where investors ask to put money into a private fund, and the fund never takes more than its limit.**

Java 25 · Spring Boot 4 · PostgreSQL 17 · React 19 · TypeScript · Docker · nginx · k6

![A fund manager tries to accept $80M when only $20M of room is left. The bar turns red past the limit.](docs/images/hard-cap.png)

*This fund may take $100M and already has $80M. Accepting another $80M would go $60M over, so the server refuses it.*

## The idea in one minute

Think of a cinema with 100 seats. Two people buy the last seat at the same moment, on two different websites. If each website looks first, sees a free seat and then sells it, the seat is sold twice.

A private fund has the same problem, with millions of dollars. It has a **hard cap**: the most money it may take. FundFlow keeps one promise:

> **A fund never goes over its hard cap, even when two acceptances arrive at the same moment on two different servers.**

Everything else in the application leads up to that moment, or records what happened.

## How it works

Three kinds of users each do one part.

```mermaid
flowchart LR
    A["<b>Investor</b><br/>fills in a profile,<br/>uploads documents"] --> B["<b>Compliance</b><br/>checks who the<br/>investor is"]
    B --> C["<b>Investor</b><br/>offers an amount<br/>to a fund"]
    C --> D["<b>Compliance</b><br/>checks the offer"]
    D --> E["<b>Fund Manager</b><br/>accepts all<br/>or part of it"]
    E --> F[("Money counted<br/>under the hard cap")]
```

At each check, the reviewer can also ask for changes or reject. An offer is always in exactly one of these states:

```mermaid
stateDiagram-v2
    state "Changes requested" as Changes
    state "Compliance approved" as Approved
    [*] --> Submitted
    Submitted --> Approved: Compliance approves
    Submitted --> Changes: reviewer asks
    Approved --> Changes: reviewer asks
    Changes --> Submitted: investor sends again
    Approved --> Accepted: Fund Manager accepts
    Accepted --> Voided: mistake undone
```

Not drawn: a reviewer can also reject an offer that is waiting for their decision, and the investor can withdraw it until there is a final decision.

<details>
<summary>New words explained</summary>

| Word | Meaning |
|---|---|
| Private fund | A pool of money from selected investors, managed by a fund manager |
| Subscription | An investor's offer to put an amount into a fund |
| KYC | "Know your customer": checking who an investor is before taking their money |
| Hard cap | The most money a fund may take, in the fund's own currency |
| Committed | The money the fund has accepted so far |
| Ledger | A list of every change to the committed amount. Lines are only added, never edited |

</details>

## The interesting part: two clicks at once

A fund has room for $100M. Two acceptances of $80M arrive together, for example from two open windows.

**The obvious way is wrong.** Both servers read the total before either one writes:

```mermaid
sequenceDiagram
    participant A as Server 1
    participant DB as Database
    participant B as Server 2
    A->>DB: How much is committed?
    B->>DB: How much is committed?
    DB-->>A: $0
    DB-->>B: $0
    Note over A,B: Both think: 80 fits in 100
    A->>DB: Add 80
    B->>DB: Add 80
    Note over DB: $160M in a $100M fund
```

**FundFlow checks and writes in one step**, so there is no gap in between:

```sql
UPDATE fund SET committed_amount = committed_amount + :amount
WHERE id = :id AND status = 'OPEN' AND committed_amount + :amount <= hard_cap
```

```mermaid
sequenceDiagram
    participant A as Server 1
    participant DB as Database
    participant B as Server 2
    A->>DB: Add 80, only if it fits
    B->>DB: Add 80, only if it fits
    Note over DB: One at a time: the second waits
    DB-->>A: Done, now $80M
    DB-->>B: Refused, 160 is more than 100
```

PostgreSQL lets only one transaction change a row at a time, and checks the condition again for the one that waited. As a second safety net, the table has a `CHECK` rule that refuses any total above the cap.

**You do not have to believe it. It is tested:**

| Test | What it shows |
|---|---|
| [`NaiveCommitTest`](backend/src/test/java/com/fundflow/subscription/NaiveCommitTest.java) | The obvious way really does put 160 in a fund of 100 |
| [`HardCapConcurrencyTest`](backend/src/test/java/com/fundflow/subscription/HardCapConcurrencyTest.java) | The safe way holds when many acceptances run at once |
| [`hard-cap-race.js`](k6/hard-cap-race.js) | Two requests to two servers at once: exactly one is accepted |
| [`hard-cap-load.js`](k6/hard-cap-load.js) | 200 acceptances from 50 parallel users for 100 places: exactly 100 succeed |

After each of these safe runs, the ledger adds up to exactly the committed amount:

![The ledger of a fund: every change, who made it, and a check that the total matches](docs/images/ledger.png)

## Try it

You only need [Docker](https://docs.docker.com/get-docker/).

```bash
docker compose up -d --build
```

Open **http://localhost:8088**. Every demo account has the password `demo1234`.

| Log in as | To see |
|---|---|
| `manager@demo.example` | The Fund Manager. **Start here** |
| `compliance@demo.example` | Compliance |
| `an@demo.example`, `lotus@demo.example` | Investors who are already approved |
| `new@demo.example` | An investor who has not filled in a profile yet |

**See the hard cap yourself:** log in as the manager and open *Subscriptions*. Two offers of $80M are waiting for a fund of $100M. Accept one, then try to accept the other. There is also a fund in Vietnamese dong.

The emails that the application sends appear at http://localhost:8025. The *Help* page answers common questions for each role. To stop, run `docker compose down`; add `-v` to delete the data too. Until then, the application starts again together with Docker.

## How it is built

```mermaid
flowchart LR
    U["Browser<br/>React"] --> N["nginx<br/>shares out the requests"]
    N --> S1["Server 1<br/>Spring Boot"]
    N --> S2["Server 2<br/>Spring Boot"]
    S1 --> DB[("PostgreSQL")]
    S2 --> DB
    S1 --> M["Mail server"]
    S2 --> M
```

Both servers run the same program and keep nothing important in their own memory, not even who is logged in. If one stops, the other carries on. During the first few seconds a request can still fail, and then clicking again is safe.

Inside, a request always takes the same path:

**Controller** (understands the web request) → **Service** (applies the business rules) → **Repository** (talks to the database)

The code is grouped by what it is about:

| Package | What it does |
|---|---|
| [`fund`](backend/src/main/java/com/fundflow/fund) | Funds and their hard cap |
| [`investor`](backend/src/main/java/com/fundflow/investor) | Investor profiles, documents and their review |
| [`subscription`](backend/src/main/java/com/fundflow/subscription) | An offer, from sending it to accepting it |
| [`ledger`](backend/src/main/java/com/fundflow/ledger) | The record of every money change |
| [`activity`](backend/src/main/java/com/fundflow/activity) | The history of who did what |
| [`notification`](backend/src/main/java/com/fundflow/notification) | Emails |
| [`security`](backend/src/main/java/com/fundflow/security) | Accounts, login and roles |

## Why it is built this way

| Problem | Solution | Why |
|---|---|---|
| Two acceptances arrive at once | One conditional `UPDATE` | Checking and writing cannot be separated. It works with any number of servers |
| The internet fails and the user clicks again | An idempotency key: a unique number for each attempt | The server recognises the repeat and keeps one offer, not two |
| A reviewer approves something that has just changed | Every decision names the version that was read | An old version is refused, and the reviewer looks again |
| A server freezes in the middle of an acceptance | The database ends a transaction that stays silent for 45 seconds | Otherwise the frozen server keeps the fund's row locked, and nobody can accept anything for that fund |
| Someone tries many passwords | After 10 wrong passwords in 15 minutes, that address must wait before it can try that account again. nginx also slows down floods of login requests | The count is one conditional statement in PostgreSQL, like the hard cap, so guessing on both servers at once does not help. Nobody can lock an account for people at other addresses |
| Something fails, and there are two servers to search | nginx gives every request an ID, and both servers write it in their logs | One ID finds the whole story of a request. Every API answer also carries it, in the `X-Request-ID` header |
| Someone breaks into a container | The application and nginx run without root, on a read-only disk, with limited memory | They can change very little there, and one container cannot use up all the memory |
| A new version is released | Files with a hash in their name are cached for a year, and the page itself is always checked | Pages open fast, and nobody is stuck on an old version |
| The mail server is down | Outbox: the email is saved together with the change and sent afterwards | No email about a change that did not happen. If sending fails, it is tried again for about 2 hours |
| Someone asks "where did this number come from?" | A ledger that the database refuses to edit | A mistake is corrected by a new line, so the history stays complete |
| People and companies need different checks | **Strategy** pattern: [`KycPolicy`](backend/src/main/java/com/fundflow/investor/KycPolicy.java) | A new type of investor is a new class, and the review process stays the same |
| One change needs a history line and an email | **Observer** pattern: [`WorkflowEvent`](backend/src/main/java/com/fundflow/common/WorkflowEvent.java) | The business code announces what happened and does not know who listens |
| Funds use dollars, euros or dong | Each fund has one currency (USD, EUR, GBP, SGD or VND) and nothing is converted | With a changing exchange rate, a fund could go over its cap without anyone doing anything |
| Should this be microservices? | No, one application | Accepting changes the offer, the fund and the ledger together. One database transaction does that safely and simply |

<details>
<summary>Limits of this project</summary>

- It records decisions about money, but does not move money.
- It runs on one computer with Docker. It has not been deployed to a public server.
- PostgreSQL is a single copy: if it stops, the application stops.
- Before a public deployment it would still need HTTPS and encryption of the KYC documents.
- The login limit counts per internet address, so an attacker with many addresses gets more attempts.
- Compliance staff confirm the sanctions check by hand. No outside service is asked.
- An email can arrive twice if a server stops right after sending it, and is given up if the mail server stays down for more than about 2 hours. A password reset email is given up sooner, because its code works for only 10 minutes.
- The key that recognises a repeated offer is kept only while the Funds page is open. If the answer is lost and the investor leaves or reloads the page before sending again, a second offer can appear. It takes no room in the fund, and the investor can withdraw it.
- The ledger is protected against changes by mistake. Someone with full control of the database could still switch that protection off.
- A password reset code is stored only as a hash, but its email holds the readable code while it waits to be sent. The code is removed once the email is sent or given up.

</details>

## For developers

<details>
<summary>Run the code without Docker images</summary>

Needs JDK 25, Node 24 or newer, and Docker for the database and the mail server.

```bash
docker compose up -d db mail
(cd backend && APP_URL=http://localhost:5173 ./mvnw spring-boot:run -Dspring-boot.run.profiles=demo)
(cd frontend && npm install && npm run dev)   # in a second terminal: http://localhost:5173
```

</details>

<details>
<summary>Run the tests</summary>

```bash
(cd backend && ./mvnw test)      # needs Docker: runs on a real PostgreSQL
```

The two scripts below need [k6](https://grafana.com/docs/k6/latest/set-up/install-k6/) and the full application from [Try it](#try-it), because they send requests to both servers. Each run adds a fund to the demo data.

```bash
k6 run k6/hard-cap-race.js
k6 run k6/hard-cap-load.js
```

GitHub Actions runs all of these for every pull request. It also scans both Docker images for critical vulnerabilities that already have a fix.

</details>

<details>
<summary>Turn on Google sign-in and real email (both optional)</summary>

All settings and their defaults are in [.env.example](.env.example).

**Google sign-in.** In [Google Cloud](https://console.cloud.google.com/auth/clients), configure the consent screen and create a Web application OAuth client. Register `http://localhost:8088/api/v1/auth/oauth2/callback/google` for Docker and `http://localhost:5173/api/v1/auth/oauth2/callback/google` for Vite. Set `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` in the Compose environment file, or export both before starting the backend locally. Leave either blank to turn Google off.

**Real email.** Without it, every message stays in the local inbox at http://localhost:8025. Set `GMAIL_USER` and `GMAIL_APP_PASSWORD` (an [app password](https://myaccount.google.com/apppasswords), not the account's own password) to send them on through Gmail as well. Messages to the `.example` demo accounts always stay local.

</details>

## License

[MIT](LICENSE) © 2026 FundFlow Team
