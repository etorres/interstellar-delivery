package es.eriktorr
package interstellar.security

import interstellar.domain.models.*
import interstellar.infrastructure.effects.mission.MissionStack
import interstellar.infrastructure.effects.mission.MissionStackBridge.{ioToMissionStack, given}
import interstellar.infrastructure.effects.mission.MissionStackInstances.given
import interstellar.infrastructure.effects.syntax.*
import interstellar.infrastructure.{DualStreamFactory, LogRecord}
import interstellar.services.{CustomsService, OrderProcessor, ShippingService}
import interstellar.support.MissionStackFixtures

import cats.data.Chain
import cats.effect.{IO, IOLocal, Ref}
import cats.mtl.Handle.handleForApplicativeError
import cats.mtl.{Ask, Chronicle, Handle, Local, Stateful}
import es.eriktorr.interstellar.domain.models
import es.eriktorr.interstellar.domain.models.ShippingError.CustomsRejection
import munit.CatsEffectSuite
import org.typelevel.log4cats.LoggerFactory
import org.typelevel.log4cats.testing.TestingLoggerFactory
import org.typelevel.log4cats.testing.TestingLoggerFactory.LogMessage
import org.typelevel.otel4s.trace.Tracer

@SuppressWarnings(Array("org.wartremover.warts.Any"))
final class SecretOpsSuite extends CatsEffectSuite with MissionStackFixtures:
  test("should redact numbers in logs and use the secret map"):
    (for
      loggerFactory <- TestingLoggerFactory.ref[IO]()
      given LoggerFactory[MissionStack] =
        DualStreamFactory.create(loggerFactory.mapK(ioToMissionStack))

      given Tracer[IO] = Tracer.noop[IO]

      shipRef <- Ref.of[IO, Ship](initialShip)
      given Stateful[MissionStack, Ship] = shipRef.stateful[MissionStack]

      given Local[IO, StarMap] <- IOLocal[StarMap](publicMap).map(_.asLocal)

      shipping = ShippingService[MissionStack]
      customs = CustomsService[MissionStack]
      processor = OrderProcessor[MissionStack](shipping, customs)
      secretOps = SecretOps[MissionStack](processor)

      (shippingError, loggedRecords, ior) <- runTest(
        program = secretOps.executeSecretMission(
          "Sector-42",
          "Medical Supplies",
          secretMap,
        ),
      )(onFailure = ())
      finalShip <- shipRef.get
      loggedMessages <- loggerFactory.logged
    yield (shippingError, loggedRecords, ior, finalShip, loggedMessages)).map:
      (shippingError, loggedRecords, ior, finalShip, loggedMessages) =>
        assert(shippingError.isEmpty, "Mission failed unexpectedly")
        assert(ior.isRight, "Unexpected customs warnings")
        checkShipStatus(finalShip, 95, 5, "Sector-42")
        checkAuditLogs(loggedRecords, "Sector-***")
        checkSystemLogs(loggedMessages, Option(finalShip), "Sector-42")

  test("should continue after a customs warning"):
    (for
      loggerFactory <- TestingLoggerFactory.ref[IO]()
      given LoggerFactory[MissionStack] =
        DualStreamFactory.create(loggerFactory.mapK(ioToMissionStack))

      given Tracer[IO] = Tracer.noop[IO]

      shipRef <- Ref.of[IO, Ship](initialShip)
      given Stateful[MissionStack, Ship] = shipRef.stateful[MissionStack]

      given Local[IO, StarMap] <- IOLocal[StarMap](publicMap).map(_.asLocal)

      shipping = ShippingService[MissionStack]
      customs = CustomsService[MissionStack]
      processor = OrderProcessor[MissionStack](shipping, customs)
      secretOps = SecretOps[MissionStack](processor)

      (shippingError, loggedRecords, ior) <- runTest(
        program = secretOps.executeSecretMission(
          "Base 1",
          "Unlicensed Space Grapes",
          publicMap ++ secretMap,
        ),
      )(onFailure = ())
      finalShip <- shipRef.get
      loggedMessages <- loggerFactory.logged
    yield (shippingError, loggedRecords, ior, finalShip, loggedMessages)).map:
      (shippingError, loggedRecords, ior, finalShip, loggedMessages) =>
        assert(shippingError.isEmpty, "Mission failed unexpectedly")
        assert(ior.isBoth, "Expected completed mission with customs warnings")
        checkShipStatus(finalShip, 96, 4, "Base 1")
        checkAuditLogs(loggedRecords, "Base ***")
        checkSystemLogs(loggedMessages, Option(finalShip), "Base 1")

  test("should log and raise CustomsRejection when customs fails fatally"):
    (for
      loggerFactory <- TestingLoggerFactory.ref[IO]()
      given LoggerFactory[MissionStack] =
        DualStreamFactory.create(loggerFactory.mapK(ioToMissionStack))

      given Tracer[IO] = Tracer.noop[IO]

      shipRef <- Ref.of[IO, Ship](initialShip)
      given Stateful[MissionStack, Ship] = shipRef.stateful[MissionStack]

      given Local[IO, StarMap] <- IOLocal[StarMap](publicMap).map(_.asLocal)

      shipping = ShippingService[MissionStack]
      customs = CustomsService[MissionStack]
      processor = OrderProcessor[MissionStack](shipping, customs)

      interceptedError <-
        processor
          .processOrder("Area 51", "Plutonium")
          .run
          .value
          .intercept[ShippingError]
      finalShip <- shipRef.get
      loggedMessages <- loggerFactory.logged
    yield (interceptedError, finalShip, loggedMessages)).map:
      (interceptedError, finalShip, loggedMessages) =>
        interceptedError match
          case CustomsRejection(planetName, cargo) =>
            checkCustomsRejection(planetName, cargo)
            shipInvariant(finalShip)
            checkSystemLogs(loggedMessages, Option.empty, "Area 51")
          case other =>
            fail(s"Expected CustomsRejection error, got $other")

  private def checkShipStatus(
      ship: Ship,
      expectedFuel: Int,
      expectedConsumption: Int,
      target: String,
  ): Unit =
    assertEquals(ship.name, "Ghost-01")
    assertEquals(
      ship.fuel,
      expectedFuel,
      s"Ship should have consumed $expectedConsumption fuel for $target",
    )

  private def shipInvariant(ship: Ship): Unit =
    assertEquals(ship.name, "Ghost-01")
    assertEquals(ship.fuel, 100, "Fuel is unchanged")

  private def checkAuditLogs(
      loggedRecords: Chain[LogRecord],
      expectedTarget: String,
  ): Unit =
    // Check context
    val context = loggedRecords.toList
      .map(_.context)
      .flatMap(_.toList)
      .distinct
      .toMap
    assertMatches(context.get("ship.name")):
      case Some(shipName) => shipName == "Ghost-***"
    assertMatches(context.get("target")):
      case Some(target) => target == expectedTarget
    // Check content
    val messages = loggedRecords.toList.map(_.message)
    assert(messages.exists(_.contains("Remaining fuel: ***")), "Logs were not redacted!")
    assert(!messages.exists(_.exists(_.isDigit)), "Raw numbers should not exist in logs")

  private def checkSystemLogs(
      loggedMessages: Vector[LogMessage],
      maybeShip: Option[Ship],
      expectedTarget: String,
  ): Unit =
    // Check context
    val context = loggedMessages.toList
      .map(_.ctx)
      .flatMap(_.toList)
      .distinct
      .toMap
    assertEquals(clue(context.get("ship.name")), maybeShip.map(_.name))
    assertMatches(context.get("target")):
      case Some(target) => target == expectedTarget
    // Check content
    maybeShip.foreach: ship =>
      val messages = loggedMessages.toList.map(_.message)
      assert(messages.exists(_.contains(ship.fuel.toString)), "Expected raw numbers")
      assert(!messages.exists(_.contains("***")), "Expected unredacted plain logs")

  private def checkCustomsRejection(planetName: String, cargo: String): Unit =
    assert(planetName == "Area 51")
    assert(cargo == "Plutonium")

  private lazy val publicMap =
    StarMap(
      Map(
        "Base 1" -> Planet("Base 1", 40),
      ),
    )

  private lazy val secretMap =
    StarMap(
      Map(
        "Sector-42" -> Planet("Sector-42", 50),
      ),
    )

  private lazy val initialShip = Ship(100, "Ghost-01")
