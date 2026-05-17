package com.example.domain

import org.apache.pekko.actor.typed.Behavior
import org.apache.pekko.cluster.sharding.typed.scaladsl.EntityTypeKey
import org.apache.pekko.persistence.typed.PersistenceId
import org.apache.pekko.persistence.typed.scaladsl.{Effect, EventSourcedBehavior, RetentionCriteria}

// ── BankAccount — EventSourcedBehavior ───────────────────────────────────────
//
// This is the WRITE side of CQRS.
//
// Three pure functions define everything:
//   commandHandler : (State, Command) => Effect[Event, State]
//   eventHandler   : (State, Event)   => State
//
// Flow per command:
//   1. commandHandler validates against current State
//   2. On success  → Effect.persist(event) → Pekko writes event to journal
//   3. eventHandler applies the event      → produces new in-memory State
//   4. thenReply sends Accepted to replyTo
//   On failure → Effect.reply(Rejected(...)) — nothing persisted
//
// On restart:
//   Pekko loads the latest snapshot (if any) then replays events after it,
//   calling eventHandler for each — no commandHandler involved.

object BankAccount {

  // EntityTypeKey is used by ClusterSharding (add later when scaling).
  // For now it doubles as a readable persistence ID prefix.
  val entityTypeKey: EntityTypeKey[Command] = EntityTypeKey[Command]("BankAccount")

  def apply(accountId: String): Behavior[Command] =
    EventSourcedBehavior[Command, Event, AccountState](
      persistenceId  = PersistenceId(entityTypeKey.name, accountId),
      emptyState     = AccountState.empty,
      commandHandler = commandHandler,
      eventHandler   = eventHandler
    )
    // Tag every event — projections use this tag to subscribe
    .withTagger(_ => Set("account"))
    // Snapshot every 100 events; keep 2 snapshots → bounded replay on restart
    .withRetention(
      RetentionCriteria.snapshotEvery(numberOfEvents = 100, keepNSnapshots = 2)
    )

  // ── Command Handler ─────────────────────────────────────────────────────────
  // Validate → persist event OR reply with rejection.
  // Side effects (replyTo) are fine here. NEVER do IO in eventHandler.

  private val commandHandler: (AccountState, Command) => Effect[Event, AccountState] = {
    (state, command) =>
      command match {

        case OpenAccount(accountId, initialBalance, replyTo) =>
          if (state.isOpen)
            Effect.reply(replyTo)(Rejected("Account already open"))
          else if (initialBalance < 0)
            Effect.reply(replyTo)(Rejected("Initial balance must be non-negative"))
          else
            Effect
              .persist(AccountOpened(accountId, initialBalance))
              .thenReply(replyTo)(_ => Accepted)

        case Deposit(amount, replyTo) =>
          if (!state.isOpen)
            Effect.reply(replyTo)(Rejected("Account is not open"))
          else if (amount <= 0)
            Effect.reply(replyTo)(Rejected("Deposit amount must be positive"))
          else
            Effect
              .persist(MoneyDeposited(amount))
              .thenReply(replyTo)(_ => Accepted)

        case Withdraw(amount, replyTo) =>
          if (!state.isOpen)
            Effect.reply(replyTo)(Rejected("Account is not open"))
          else if (amount <= 0)
            Effect.reply(replyTo)(Rejected("Withdrawal amount must be positive"))
          else if (amount > state.balance)
            Effect.reply(replyTo)(Rejected("Insufficient funds"))
          else
            Effect
              .persist(MoneyWithdrawn(amount))
              .thenReply(replyTo)(_ => Accepted)

        case GetBalance(replyTo) =>
          // Pure query — reads in-memory state, persists nothing
          Effect.reply(replyTo)(state.balance)
      }
  }

  // ── Event Handler ───────────────────────────────────────────────────────────
  // PURE function: (State, Event) => State
  // No side effects. No IO. Called during normal processing AND on replay.

  private val eventHandler: (AccountState, Event) => AccountState = {
    (state, event) =>
      event match {
        case AccountOpened(id, balance) =>
          state.copy(accountId = id, balance = balance, isOpen = true)

        case MoneyDeposited(amount) =>
          state.copy(balance = state.balance + amount)

        case MoneyWithdrawn(amount) =>
          state.copy(balance = state.balance - amount)
      }
  }
}
