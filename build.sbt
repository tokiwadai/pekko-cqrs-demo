val ScalaVersion     = "2.13.16"
val PekkoVersion     = "1.1.3"
val PekkoProjVersion = "1.1.0"
val SlickVersion     = "3.5.1"

lazy val root = project
  .in(file("."))
  .settings(
    name         := "pekko-cqrs-demo",
    version      := "0.1.0",
    scalaVersion := ScalaVersion,
    scalacOptions ++= Seq("-deprecation", "-feature", "-unchecked"),

    libraryDependencies ++= Seq(

      // ── Core ────────────────────────────────────────────────────────────
      "org.apache.pekko" %% "pekko-actor-typed"           % PekkoVersion,
      "org.apache.pekko" %% "pekko-stream"                % PekkoVersion,
      "org.apache.pekko" %% "pekko-cluster-sharding-typed" % PekkoVersion,

      // ── Write side: Event Sourcing ───────────────────────────────────────
      "org.apache.pekko" %% "pekko-persistence-typed"     % PekkoVersion,
      "org.apache.pekko" %% "pekko-serialization-jackson" % PekkoVersion,

      // ── Journal: PostgreSQL via JDBC ─────────────────────────────────────
      "org.apache.pekko"   %% "pekko-persistence-jdbc"    % "1.1.0",
      "com.typesafe.slick" %% "slick"                     % SlickVersion,
      "com.typesafe.slick" %% "slick-hikaricp"            % SlickVersion,
      "org.postgresql"      % "postgresql"                % "42.7.3",

      // ── Read side: Projections ───────────────────────────────────────────
      "org.apache.pekko" %% "pekko-projection-core"         % PekkoProjVersion,
      "org.apache.pekko" %% "pekko-projection-eventsourced" % PekkoProjVersion,
      "org.apache.pekko" %% "pekko-projection-slick"        % PekkoProjVersion,

      // ── Logging ──────────────────────────────────────────────────────────
      "ch.qos.logback"    % "logback-classic"              % "1.5.6",

      // ── Test ─────────────────────────────────────────────────────────────
      "org.apache.pekko" %% "pekko-persistence-testkit"   % PekkoVersion     % Test,
      "org.apache.pekko" %% "pekko-actor-testkit-typed"   % PekkoVersion     % Test,
      "org.scalatest"    %% "scalatest"                   % "3.2.18"         % Test,
    )
  )
