package com.example.domain

import org.apache.pekko.actor.testkit.typed.scaladsl.ScalaTestWithActorTestKit
import org.apache.pekko.persistence.testkit.scaladsl.EventSourcedBehaviorTestKit
import org.apache.pekko.persistence.testkit.scaladsl.EventSourcedBehaviorTestKit.SerializationSettings
import org.scalatest.BeforeAndAfterEach
import org.scalatest.wordspec.AnyWordSpecLike

class BankAccountSpec
    extends ScalaTestWithActorTestKit(EventSourcedBehaviorTestKit.config)
    with AnyWordSpecLike
    with BeforeAndAfterEach {

  // One eventTestKit instance per test class — reset between each test via clear()
  private val eventTestKit =
    EventSourcedBehaviorTestKit[Command, Event, AccountState](
      system,
      BankAccount("test-acc-001"),
      // Verifies all Commands / Events / State can round-trip through Jackson CBOR.
      // Catches missing @JsonSubTypes and non-serializable fields early.
      SerializationSettings.disabled // enable once Jackson is fully configured
    )

  override protected def beforeEach(): Unit = {
    super.beforeEach()
    eventTestKit.clear() // wipe in-memory journal, reset to AccountState.empty
  }

  // ── Happy path ─────────────────────────────────────────────────────────────

  "BankAccount" should {

    "open with a valid initial balance" in {
      val result = eventTestKit.runCommand(OpenAccount("test-acc-001", BigDecimal(500), _))

      result.reply                shouldBe Accepted
      result.event                shouldBe AccountOpened("test-acc-001", BigDecimal(500))
      result.state.balance        shouldBe BigDecimal(500)
      result.state.isOpen         shouldBe true
      result.state.accountId      shouldBe "test-acc-001"
    }

    "accept a deposit after opening" in {
      eventTestKit.runCommand(OpenAccount("test-acc-001", BigDecimal(500), _))

      val result = eventTestKit.runCommand(Deposit(BigDecimal(200), _))

      result.reply         shouldBe Accepted
      result.event         shouldBe MoneyDeposited(BigDecimal(200))
      result.state.balance shouldBe BigDecimal(700)
    }

    "accept a valid withdrawal" in {
      eventTestKit.runCommand(OpenAccount("test-acc-001", BigDecimal(500), _))

      val result = eventTestKit.runCommand(Withdraw(BigDecimal(100), _))

      result.reply         shouldBe Accepted
      result.event         shouldBe MoneyWithdrawn(BigDecimal(100))
      result.state.balance shouldBe BigDecimal(400)
    }

    "return in-memory balance without persisting" in {
      eventTestKit.runCommand(OpenAccount("test-acc-001", BigDecimal(500), _))
      eventTestKit.runCommand(Deposit(BigDecimal(50), _))

      val result = eventTestKit.runCommand(GetBalance(_))

      result.reply       shouldBe BigDecimal(550)
      result.hasNoEvents shouldBe true  // queries never write to journal
    }

    "accumulate balance across multiple operations" in {
      eventTestKit.runCommand(OpenAccount("test-acc-001", BigDecimal(1000), _))
      eventTestKit.runCommand(Deposit(BigDecimal(500), _))
      eventTestKit.runCommand(Deposit(BigDecimal(250), _))
      eventTestKit.runCommand(Withdraw(BigDecimal(300), _))

      val result = eventTestKit.runCommand(GetBalance(_))
      result.reply shouldBe BigDecimal(1450)
    }

    // ── Rejection paths ────────────────────────────────────────────────────

    "reject opening an already-open account" in {
      eventTestKit.runCommand(OpenAccount("test-acc-001", BigDecimal(500), _))

      val result = eventTestKit.runCommand(OpenAccount("test-acc-001", BigDecimal(999), _))

      result.reply         shouldBe Rejected("Account already open")
      result.hasNoEvents   shouldBe true
      result.state.balance shouldBe BigDecimal(500) // unchanged
    }

    "reject a negative initial balance" in {
      val result = eventTestKit.runCommand(OpenAccount("test-acc-001", BigDecimal(-1), _))

      result.reply       shouldBe Rejected("Initial balance must be non-negative")
      result.hasNoEvents shouldBe true
      result.state.isOpen shouldBe false
    }

    "reject deposit on unopened account" in {
      val result = eventTestKit.runCommand(Deposit(BigDecimal(100), _))

      result.reply       shouldBe Rejected("Account is not open")
      result.hasNoEvents shouldBe true
    }

    "reject zero or negative deposit" in {
      eventTestKit.runCommand(OpenAccount("test-acc-001", BigDecimal(500), _))

      val resultZero = eventTestKit.runCommand(Deposit(BigDecimal(0), _))
      resultZero.reply shouldBe Rejected("Deposit amount must be positive")

      val resultNeg = eventTestKit.runCommand(Deposit(BigDecimal(-50), _))
      resultNeg.reply shouldBe Rejected("Deposit amount must be positive")
    }

    "reject withdrawal exceeding balance" in {
      eventTestKit.runCommand(OpenAccount("test-acc-001", BigDecimal(100), _))

      val result = eventTestKit.runCommand(Withdraw(BigDecimal(101), _))

      result.reply         shouldBe Rejected("Insufficient funds")
      result.hasNoEvents   shouldBe true
      result.state.balance shouldBe BigDecimal(100) // unchanged
    }

    "reject withdrawal on unopened account" in {
      val result = eventTestKit.runCommand(Withdraw(BigDecimal(50), _))

      result.reply       shouldBe Rejected("Account is not open")
      result.hasNoEvents shouldBe true
    }

    // ── Event replay / restart ─────────────────────────────────────────────
    // This is the most important ES-specific test:
    // prove that replaying events produces exactly the same state as
    // running commands live.

    "rebuild correct state after restart" in {
      eventTestKit.runCommand(OpenAccount("test-acc-001", BigDecimal(500), _))
      eventTestKit.runCommand(Deposit(BigDecimal(200), _))
      eventTestKit.runCommand(Withdraw(BigDecimal(100), _))

      val stateBefore = eventTestKit.getState()

      eventTestKit.restart() // replays journal: emptyState → AccountOpened → Deposited → Withdrawn

      val stateAfter = eventTestKit.getState()

      stateAfter          shouldBe stateBefore
      stateAfter.balance  shouldBe BigDecimal(600)
      stateAfter.isOpen   shouldBe true
    }

    "remain consistent after multiple restarts" in {
      eventTestKit.runCommand(OpenAccount("test-acc-001", BigDecimal(1000), _))
      eventTestKit.runCommand(Deposit(BigDecimal(500), _))

      eventTestKit.restart()
      eventTestKit.runCommand(Withdraw(BigDecimal(200), _))

      eventTestKit.restart()

      eventTestKit.getState().balance shouldBe BigDecimal(1300)
    }
  }
}
