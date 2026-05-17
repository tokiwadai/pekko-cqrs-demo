package com.example.projection

import slick.jdbc.PostgresProfile.api._

import java.time.Instant
import scala.concurrent.Future

// ── Read Model Row ────────────────────────────────────────────────────────────

case class AccountSummaryRow(
  accountId:   String,
  balance:     BigDecimal,
  isOpen:      Boolean,
  lastUpdated: Instant
)

// ── Slick Table Definition ────────────────────────────────────────────────────

class AccountSummaryTable(tag: Tag)
    extends Table[AccountSummaryRow](tag, "account_summary") {

  def accountId   = column[String]("account_id", O.PrimaryKey)
  def balance     = column[BigDecimal]("balance")
  def isOpen      = column[Boolean]("is_open")
  def lastUpdated = column[Instant]("last_updated")

  def * = (accountId, balance, isOpen, lastUpdated).mapTo[AccountSummaryRow]
}

// ── Repository — query the read model ────────────────────────────────────────
//
// This is what the QUERY side of CQRS reads from.
// The projection handler writes here; APIs/services read from here.

class AccountRepository(db: slick.jdbc.JdbcBackend#Database) {

  private val accounts = TableQuery[AccountSummaryTable]

  def findById(accountId: String): Future[Option[AccountSummaryRow]] =
    db.run(accounts.filter(_.accountId === accountId).result.headOption)

  def findAll(): Future[Seq[AccountSummaryRow]] =
    db.run(accounts.result)

  // Used internally by the projection handler
  def upsert(row: AccountSummaryRow): DBIO[Int] =
    accounts.insertOrUpdate(row)

  def updateBalance(
    accountId:   String,
    newBalance:  BigDecimal,
    lastUpdated: Instant
  ): DBIO[Int] =
    accounts
      .filter(_.accountId === accountId)
      .map(r => (r.balance, r.lastUpdated))
      .update((newBalance, lastUpdated))
}
