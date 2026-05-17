# pekko-cqrs-demo

A minimal but complete **Event Sourcing + CQRS** project using:

- **Apache Pekko** (free, Apache 2.0 fork of Akka)
- **pekko-persistence-typed** — write side (`EventSourcedBehavior`)
- **pekko-persistence-jdbc** — PostgreSQL journal + snapshot store
- **pekko-projection-slick** — read side (exactly-once projection)
- **Scala 2.13** / **sbt**

---

## Project Structure

```
src/main/scala/com/example/
├── CborSerializable.scala          ← serialization marker trait
├── Main.scala                      ← bootstrap + demo scenario
├── domain/
│   ├── Commands.scala              ← write-side intent (Command, Response)
│   ├── Events.scala                ← persisted facts
│   ├── State.scala                 ← aggregate state
│   └── BankAccount.scala           ← EventSourcedBehavior (write side)
└── projection/
    ├── AccountRepository.scala     ← Slick read model + queries
    ├── AccountProjectionHandler.scala ← event → read model updates
    └── AccountProjection.scala     ← wires source + handler + exactly-once
```

---

## Quick Start

### 1. Start PostgreSQL

```bash
docker compose up -d
```

The schema (`create-tables.sql`) is applied automatically on first start.

### 2. Run the app

```bash
sbt run
```

You should see output like:

```
[WRITE] OpenAccount  → Accepted
[WRITE] Deposit 200  → Accepted
[WRITE] Withdraw 100 → Accepted
[WRITE] Withdraw 9999 (should reject) → Rejected(Insufficient funds)
[WRITE] In-memory balance (from actor state) → 600
[READ]  account_summary row → Some(AccountSummaryRow(acc-001,600,true,...))

✅ Demo complete.
```

### 3. Run the tests

```bash
sbt test
```

Tests use `EventSourcedBehaviorTestKit` — fully in-memory, no database needed.

---

## Key Concepts

### Write Side — `EventSourcedBehavior`

```
Command → commandHandler → Effect.persist(Event) → journal (Postgres)
                                                 ↓
                                           eventHandler → new State
```

- **commandHandler**: validates, decides what to persist. May have side effects (reply).
- **eventHandler**: pure function, applies event to state. Called on replay too — never do IO here.

### Read Side — Projection

```
journal (tagged "account") → AccountProjectionHandler → account_summary table
```

- Runs as a separate actor, consumes events in order.
- `SlickProjection.exactlyOnce` — offset + read model updated atomically.

---

## Environment Variables

| Variable      | Default                                        |
|---------------|------------------------------------------------|
| `DB_URL`      | `jdbc:postgresql://localhost:5432/pekko_cqrs`  |
| `DB_USER`     | `postgres`                                     |
| `DB_PASSWORD` | `postgres`                                     |

---

## Next Steps

- Add `ClusterSharding` to distribute `BankAccount` actors across nodes
- Add `pekko-http` routes to expose commands (POST) and queries (GET)
- Enable `SerializationSettings.enabled` in tests once Jackson is configured
- Add more projections (e.g. transaction history, audit log)
