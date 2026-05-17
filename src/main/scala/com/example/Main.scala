package com.example

import com.example.domain._
import com.example.projection._
import org.apache.pekko.actor.typed.scaladsl.AskPattern._
import org.apache.pekko.actor.typed.scaladsl.Behaviors
import org.apache.pekko.actor.typed.{ActorSystem, Behavior}
import org.apache.pekko.cluster.sharding.typed.scaladsl.{ClusterSharding, Entity, EntityRef}
import org.apache.pekko.projection.ProjectionBehavior
import org.apache.pekko.util.Timeout
import slick.basic.DatabaseConfig
import slick.jdbc.PostgresProfile

import scala.concurrent.duration._
import scala.concurrent.{Await, ExecutionContext}
import scala.util.{Failure, Success}

// ── Main ──────────────────────────────────────────────────────────────────────
//
// Bootstraps:
//   1. Slick DB connection
//   2. BankAccount actor (EventSourcedBehavior)
//   3. AccountProjection actor (reads journal → updates read model)
//   4. A small demo scenario to exercise both write and read sides

object Main {

  def apply(): Behavior[Nothing] =
    Behaviors.setup[DemoTick.type] { context =>
      implicit val system: ActorSystem[_] = context.system
      implicit val ec: ExecutionContext   = context.executionContext
      implicit val timeout: Timeout       = Timeout(5.seconds)

      // ── 1. Database ────────────────────────────────────────────────────────
      val dbConfig = DatabaseConfig.forConfig[PostgresProfile]("slick")
      val repo     = new AccountRepository(dbConfig.db)

      // ── 2. Write side — initialize sharding, get an EntityRef ─────────────
      val sharding = ClusterSharding(system)
      sharding.init(Entity(BankAccount.entityTypeKey)(ctx => BankAccount(ctx.entityId)))
      val account: EntityRef[Command] = sharding.entityRefFor(BankAccount.entityTypeKey, "acc-001")

      // ── 3. Read side — spawn the projection actor ──────────────────────────
      val projectionBehavior = AccountProjection.build(system, dbConfig, repo)
      context.spawn(projectionBehavior, "account-projection")

      // ── 4. Demo scenario ───────────────────────────────────────────────────
      //
      // We give the projection a moment to start before we fire commands,
      // then run through open → deposit → withdraw → query.

      context.scheduleOnce(1.second, context.self, DemoTick)

      Behaviors.receiveMessage {
        case DemoTick =>
          runDemo(account, repo)
          Behaviors.same
      }
    }.narrow

  // ── Demo ───────────────────────────────────────────────────────────────────

  private case object DemoTick

  private def runDemo(
    account: EntityRef[Command],
    repo:    AccountRepository
  )(implicit
    system:  ActorSystem[_],
    ec:      ExecutionContext,
    timeout: Timeout
  ): Unit = {

    import org.apache.pekko.actor.typed.scaladsl.AskPattern._

    val scenario = for {
      r1 <- account.ask(OpenAccount("acc-001", BigDecimal(500), _))
      _   = println(s"[WRITE] OpenAccount  → $r1")

      r2 <- account.ask(Deposit(BigDecimal(200), _))
      _   = println(s"[WRITE] Deposit 200  → $r2")

      r3 <- account.ask(Withdraw(BigDecimal(100), _))
      _   = println(s"[WRITE] Withdraw 100 → $r3")

      r4 <- account.ask(Withdraw(BigDecimal(9999), _))
      _   = println(s"[WRITE] Withdraw 9999 (should reject) → $r4")

      bal <- account.ask(GetBalance)
      _    = println(s"[WRITE] In-memory balance (from actor state) → $bal")

      // Give projection a moment to process events then query the read model
      _ <- org.apache.pekko.pattern.after(500.millis)(
             repo.findById("acc-001")
           )
      summary <- repo.findById("acc-001")
      _         = println(s"[READ]  account_summary row → $summary")

    } yield ()

    scenario.onComplete {
      case Success(_) => println("\n✅ Demo complete.")
      case Failure(e) => println(s"\n❌ Demo failed: ${e.getMessage}")
    }
  }

  // ── Entry point ────────────────────────────────────────────────────────────

  def main(args: Array[String]): Unit = {
    val system = ActorSystem[Nothing](Main(), "PekkoCqrsDemo")

    // Keep running until Ctrl-C
    sys.addShutdownHook {
      system.terminate()
      Await.result(system.whenTerminated, 10.seconds)
    }
  }
}
