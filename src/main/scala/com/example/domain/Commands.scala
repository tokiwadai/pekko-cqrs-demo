package com.example.domain

import org.apache.pekko.actor.typed.ActorRef
import com.example.CborSerializable

// ── Responses ────────────────────────────────────────────────────────────────

sealed trait Response                        extends CborSerializable
case object Accepted                         extends Response
case class Rejected(reason: String)          extends Response

// ── Commands ─────────────────────────────────────────────────────────────────
//
// Each command carries a `replyTo: ActorRef[Response]` — the typed "return
// address" the actor uses to send back Accepted / Rejected.
// This replaces the untyped sender() from classic Akka.

sealed trait Command extends CborSerializable

case class OpenAccount(
  accountId:      String,
  initialBalance: BigDecimal,
  replyTo:        ActorRef[Response]
) extends Command

case class Deposit(
  amount:  BigDecimal,
  replyTo: ActorRef[Response]
) extends Command

case class Withdraw(
  amount:  BigDecimal,
  replyTo: ActorRef[Response]
) extends Command

case class GetBalance(
  replyTo: ActorRef[BigDecimal]
) extends Command
