package com.example.projection

import com.example.domain.Event
import org.apache.pekko.actor.typed.ActorSystem
import org.apache.pekko.persistence.jdbc.query.scaladsl.JdbcReadJournal
import org.apache.pekko.persistence.query.Offset
import org.apache.pekko.projection.eventsourced.scaladsl.EventSourcedProvider
import org.apache.pekko.projection.scaladsl.SourceProvider
import org.apache.pekko.projection.slick.SlickProjection
import org.apache.pekko.projection.{ProjectionBehavior, ProjectionId}
import slick.basic.DatabaseConfig
import slick.jdbc.PostgresProfile

// ── AccountProjection ─────────────────────────────────────────────────────────
//
// Wires together:
//   Source   : events tagged "account" from the JDBC read journal
//   Handler  : AccountProjectionHandler (updates account_summary table)
//   Guarantee: exactlyOnce — offset + read model updated in one transaction
//
// ProjectionBehavior wraps it into an Actor you can spawn in Main.

object AccountProjection {

  def build(
    system:    ActorSystem[_],
    dbConfig:  DatabaseConfig[PostgresProfile],
    repo:      AccountRepository
  ): org.apache.pekko.actor.typed.Behavior[ProjectionBehavior.Command] = {
    implicit val sys: ActorSystem[_] = system

    // Source: all events with tag "account" from the journal
    val sourceProvider: SourceProvider[Offset, org.apache.pekko.projection.eventsourced.EventEnvelope[Event]] =
      EventSourcedProvider.eventsByTag[Event](
        system             = system,
        readJournalPluginId = JdbcReadJournal.Identifier,
        tag                = "account"
      )

    // Projection: exactly-once delivery via Slick transaction
    val projection = SlickProjection.exactlyOnce(
      projectionId   = ProjectionId("account-projection", "account-tag"),
      sourceProvider = sourceProvider,
      databaseConfig = dbConfig,
      handler        = () => new AccountProjectionHandler(repo) // PROJECT HANDLER
    )

    ProjectionBehavior(projection)
  }
}
