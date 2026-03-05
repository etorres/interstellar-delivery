ThisBuild / organization := "es.eriktorr"
ThisBuild / version := "1.0.0"
ThisBuild / idePackagePrefix := Some("es.eriktorr")
Global / excludeLintKeys += idePackagePrefix

ThisBuild / scalaVersion := "3.8.1"

ThisBuild / semanticdbEnabled := true
ThisBuild / javacOptions ++= Seq("-source", "25", "-target", "25")

Global / cancelable := true
Global / fork := true
Global / onChangedBuildSource := ReloadOnSourceChanges

addCommandAlias(
  "check",
  "; undeclaredCompileDependenciesTest; unusedCompileDependenciesTest; scalafixAll; scalafmtSbtCheck; scalafmtCheckAll",
)

lazy val contribWarts = Seq(
  ContribWart.MissingOverride,
  ContribWart.OldTime,
  ContribWart.SomeApply,
  ContribWart.UnsafeInheritance,
)
lazy val warts = Warts.unsafe.filter(_ != Wart.DefaultArguments) ++ contribWarts

lazy val withBaseSettings: Project => Project =
  _.settings(
    run / javaOptions += "--sun-misc-unsafe-memory-access=allow",
    Test / javaOptions += "--sun-misc-unsafe-memory-access=allow",
    tpolecatDevModeOptions ++= Set(
      org.typelevel.scalacoptions.ScalacOptions.javaOutputVersion("25"),
      org.typelevel.scalacoptions.ScalacOptions.warnError,
      org.typelevel.scalacoptions.ScalacOptions.warnSafeInit,
      org.typelevel.scalacoptions.ScalacOptions.privateExplicitNulls,
    ),
    tpolecatExcludeOptions ++= Set(
      org.typelevel.scalacoptions.ScalacOptions.fatalWarnings,
    ),
    Compile / compile / wartremoverErrors ++= warts,
    Test / compile / wartremoverErrors ++= warts,
    Compile / doc / sources := Seq(),
    Test / envVars := Map(
      "SBT_TEST_ENV_VARS" -> "true",
      "OTEL_SERVICE_NAME" -> "interstellar-fleet",
      "OTEL_EXPORTER_OTLP_ENDPOINT" -> "http://localhost:4318",
      "OTEL_EXPORTER_OTLP_PROTOCOL" -> "http/protobuf",
      "OTEL_LOGS_EXPORTER" -> "none",
      "OTEL_METRICS_EXPORTER" -> "none",
      "OTEL_TRACES_EXPORTER" -> "otlp",
      "OTEL_PROPAGATORS" -> "tracecontext,baggage",
    ),
    testFrameworks += TestFrameworks.MUnit,
    Test / logBuffered := false,
  )

lazy val withMunitCatsEffect: Project => Project =
  withBaseSettings.compose(
    _.settings(
      libraryDependencies ++= Seq(
        "org.typelevel" %% "munit-cats-effect" % "2.1.0" % Test,
      ),
    ),
  )

lazy val core =
  (project in file("modules/core"))
    .configure(withMunitCatsEffect)
    .settings(
      name := "core",
      libraryDependencies ++= Seq(
        "org.typelevel" %% "cats-core" % "2.13.0",
        "org.typelevel" %% "cats-effect" % "3.6.3" % Test,
        "org.typelevel" %% "cats-mtl" % "1.6.0",
        "org.typelevel" %% "log4cats-core" % "2.7.1",
        "org.typelevel" %% "log4cats-testing" % "2.7.1" % Test,
        "org.typelevel" %% "otel4s-core-common" % "0.15.1",
        "org.typelevel" %% "otel4s-core-trace" % "0.15.1",
      ),
    )
    .dependsOn(testSupport % "compile->test")

lazy val runtimeSync =
  (project in file("modules/runtime-sync"))
    .configure(withMunitCatsEffect)
    .settings(
      name := "runtime-sync",
      libraryDependencies ++= Seq(
        "org.typelevel" %% "cats-core" % "2.13.0",
        "org.typelevel" %% "cats-kernel" % "2.13.0",
        "org.typelevel" %% "cats-mtl" % "1.6.0",
        "org.typelevel" %% "log4cats-core" % "2.7.1",
        "org.typelevel" %% "otel4s-core-trace" % "0.15.1",
      ),
    )
    .dependsOn(core % "compile->compile;test->test")
    .dependsOn(testSupport % "compile->test")

lazy val runtimeAsync =
  (project in file("modules/runtime-async"))
    .configure(withMunitCatsEffect)
    .settings(
      name := "runtime-async",
      libraryDependencies ++= Seq(
        "org.typelevel" %% "cats-core" % "2.13.0",
        "org.typelevel" %% "cats-effect" % "3.6.3",
        "org.typelevel" %% "cats-effect-kernel" % "3.6.3",
        "org.typelevel" %% "cats-mtl" % "1.6.0",
        "org.typelevel" %% "log4cats-core" % "2.7.1",
        "org.typelevel" %% "otel4s-core-common" % "0.15.1",
        "org.typelevel" %% "otel4s-core-trace" % "0.15.1",
      ),
    )
    .dependsOn(core % "compile->compile;test->test")
    .dependsOn(testSupport % "compile->test")

lazy val runtimeStreaming =
  (project in file("modules/runtime-streaming"))
    .configure(withMunitCatsEffect)
    .settings(
      name := "runtime-streaming",
      libraryDependencies ++= Seq(
        "co.fs2" %% "fs2-core" % "3.12.2",
        "org.typelevel" %% "cats-core" % "2.13.0",
        "org.typelevel" %% "cats-effect" % "3.6.3",
        "org.typelevel" %% "cats-effect-kernel" % "3.6.3",
        "org.typelevel" %% "cats-effect-std" % "3.6.3",
        "org.typelevel" %% "cats-mtl" % "1.6.0",
        "org.typelevel" %% "log4cats-core" % "2.7.1",
        "org.typelevel" %% "otel4s-core-common" % "0.15.1",
        "org.typelevel" %% "otel4s-core-trace" % "0.15.1",
      ),
    )
    .dependsOn(core % "compile->compile;test->test")
    .dependsOn(testSupport % "compile->test")

lazy val interstellarFleet =
  (project in file("modules/interstellar-fleet"))
    .configure(withMunitCatsEffect)
    .settings(
      name := "interstellar-fleet",
      libraryDependencies ++= Seq(
        "co.fs2" %% "fs2-core" % "3.12.2",
        "co.fs2" %% "fs2-io" % "3.12.2",
        "com.comcast" %% "ip4s-core" % "3.7.0",
        "com.h2database" % "h2" % "2.4.240",
        "com.lmax" % "disruptor" % "3.4.4" % Runtime,
        "io.circe" %% "circe-core" % "0.14.15",
        "org.apache.logging.log4j" % "log4j-core" % "2.25.3" % Runtime,
        "org.apache.logging.log4j" % "log4j-layout-template-json" % "2.25.3" % Runtime,
        "org.apache.logging.log4j" % "log4j-slf4j2-impl" % "2.25.3" % Runtime,
        "org.http4s" %% "http4s-circe" % "0.23.33",
        "org.http4s" %% "http4s-core" % "0.23.33",
        "org.http4s" %% "http4s-dsl" % "0.23.33",
        "org.http4s" %% "http4s-ember-server" % "0.23.33",
        "org.http4s" %% "http4s-otel4s-middleware-core-server" % "0.16.0",
        "org.http4s" %% "http4s-otel4s-middleware-metrics" % "0.16.0",
        "org.http4s" %% "http4s-otel4s-middleware-trace-core" % "0.16.0",
        "org.http4s" %% "http4s-otel4s-middleware-trace-client" % "0.16.0",
        "org.http4s" %% "http4s-otel4s-middleware-trace-server" % "0.16.0",
        "org.http4s" %% "http4s-server" % "0.23.33",
        "org.tpolecat" %% "doobie-core" % "1.0.0-RC12",
        "org.tpolecat" %% "doobie-free" % "1.0.0-RC12",
        "org.tpolecat" %% "doobie-h2" % "1.0.0-RC12",
        "org.typelevel" %% "cats-core" % "2.13.0",
        "org.typelevel" %% "cats-effect" % "3.6.3",
        "org.typelevel" %% "cats-effect-kernel" % "3.6.3",
        "org.typelevel" %% "cats-effect-std" % "3.6.3",
        "org.typelevel" %% "cats-free" % "2.13.0",
        "org.typelevel" %% "cats-kernel" % "2.13.0",
        "org.typelevel" %% "cats-mtl" % "1.6.0",
        "org.typelevel" %% "kittens" % "3.5.0",
        "org.typelevel" %% "log4cats-core" % "2.7.1",
        "org.typelevel" %% "log4cats-slf4j" % "2.7.1",
        "org.typelevel" %% "otel4s-core-common" % "0.15.1",
        "org.typelevel" %% "otel4s-core-metrics" % "0.15.1",
        "org.typelevel" %% "otel4s-core-trace" % "0.15.1",
        "org.typelevel" %% "otel4s-sdk" % "0.16.1",
        "org.typelevel" %% "otel4s-sdk-common" % "0.16.1",
        "org.typelevel" %% "otel4s-sdk-exporter" % "0.16.1",
      ),
    )
    .dependsOn(core % "compile->compile;test->test")
    .dependsOn(testSupport % "compile->test")

lazy val testSupport =
  (project in file("modules/test-support"))
    .configure(withBaseSettings)
    .settings(
      name := "test-support",
      libraryDependencies ++= Seq(
//        "org.scalameta" %% "munit" % "1.2.3",
      ),
    )

lazy val root =
  (project in file("."))
    .aggregate(
      core,
      interstellarFleet,
      runtimeSync,
      runtimeAsync,
      runtimeStreaming,
      testSupport,
    )
    .configure(withBaseSettings)
    .settings(
      name := "interstellar-delivery",
      publish := {},
      publishLocal := {},
    )
