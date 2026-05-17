package com.example.domain

import com.example.CborSerializable

// ── State ────────────────────────────────────────────────────────────────────
//
// Rebuilt by replaying events from the journal on actor restart.
// Must be serializable (CborSerializable) so it can be written to the
// snapshot store — avoiding a full journal replay every startup.
//
// Keep State dumb: no business logic here, only data.

case class AccountState(
  accountId: String,
  balance:   BigDecimal,
  isOpen:    Boolean
) extends CborSerializable

object AccountState {
  // The actor starts here before any events are applied
  val empty: AccountState = AccountState(
    accountId = "",
    balance   = BigDecimal(0),
    isOpen    = false
  )
}
