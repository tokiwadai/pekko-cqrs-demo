package com.example.domain

import com.example.CborSerializable

// ── Events ───────────────────────────────────────────────────────────────────
//
// Events are immutable facts that DID happen.
// They are what gets written to the journal (PostgreSQL).
// The event handler replays them to rebuild State on actor restart.
//
// All must extend CborSerializable so Jackson CBOR can round-trip them.

sealed trait Event extends CborSerializable

case class AccountOpened(
  accountId:      String,
  initialBalance: BigDecimal
) extends Event

case class MoneyDeposited(
  amount: BigDecimal
) extends Event

case class MoneyWithdrawn(
  amount: BigDecimal
) extends Event
