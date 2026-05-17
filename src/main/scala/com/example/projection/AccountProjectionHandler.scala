package com.example.projection

import com.example.domain._
import org.apache.pekko.Done
import org.apache.pekko.projection.eventsourced.EventEnvelope
import org.apache.pekko.projection.slick.SlickHandler
import org.slf4j.LoggerFactory
import slick.dbio.DBIO
import slick.jdbc.PostgresProfile.api._

import java.time.Instant
import scala.concurrent.ExecutionContext

// ── AccountProjectionHandler ──────────────────────────────────────────────────
//
// The READ side of CQRS.
//
// Pekko Projections calls `process()` for each event from the journal,
// in order, exactly once (SlickHandler gives us exactly-once via a DB
// transaction that atomically updates both the read model and the offset).
//
// This handler translates domain Events → account_summary table rows.
// The read model is intentionally denormalized for fast queries.

class AccountProjectionHandler(repo: AccountRepository)
    extends SlickHandler[EventEnvelope[Event]] {

  private implicit val ec: ExecutionContext = ExecutionContext.parasitic
  private val log = LoggerFactory.getLogger(getClass)

  override def process(envelope: EventEnvelope[Event]): DBIO[Done] = {
    val accountId = envelope.persistenceId
      .stripPrefix(s"${BankAccount.entityTypeKey.name}|") // remove "BankAccount|" prefix

    log.debug("Processing event for account {}: {}", accountId, envelope.event)

    envelope.event match {

      case AccountOpened(id, initialBalance) =>
        log.info("Account opened: {} with balance {}", id, initialBalance)
        repo.upsert(
          AccountSummaryRow(
            accountId   = id,
            balance     = initialBalance,
            isOpen      = true,
            lastUpdated = Instant.now()
          )
        ).map(_ => Done)

      case MoneyDeposited(amount) =>
        // We need the current balance to add to it.
        // In SlickHandler we can chain DBIO actions in one transaction.
        for {
          current <- repo.accounts
                       .filter(_.accountId === accountId)
                       .map(_.balance)
                       .result
                       .headOption
          newBalance = current.getOrElse(BigDecimal(0)) + amount
          _ <- repo.updateBalance(accountId, newBalance, Instant.now())
        } yield Done

      case MoneyWithdrawn(amount) =>
        for {
          current <- repo.accounts
                       .filter(_.accountId === accountId)
                       .map(_.balance)
                       .result
                       .headOption
          newBalance = current.getOrElse(BigDecimal(0)) - amount
          _ <- repo.updateBalance(accountId, newBalance, Instant.now())
        } yield Done
    }
  }

  // Expose the table reference so we can chain queries in DBIO blocks above
  implicit class RepoOps(r: AccountRepository) {
    def accounts = slick.jdbc.PostgresProfile.api.TableQuery[AccountSummaryTable]
  }
}
