package es.eriktorr
package interstellar.security

import interstellar.domain.models.*
import interstellar.infrastructure.{DualStreamFactory, LogRecord}
import interstellar.security.SecretOps
import interstellar.services.{CustomsService, OrderProcessor, ShippingService}

import cats.{Eval, MonadError, MonadThrow}
import cats.data.*
import cats.mtl.Handle
import cats.mtl.Handle.handleKleisli
import munit.FunSuite
import org.typelevel.log4cats.LoggerFactory
import org.typelevel.log4cats.noop.NoOpFactory
import org.typelevel.otel4s.trace.Tracer

@SuppressWarnings(Array("org.wartremover.warts.Any", "org.wartremover.warts.AsInstanceOf"))
final class SecretOpsSuite extends FunSuite:
  test("should redact numbers in logs and use the secret map"):
    type FatalErrorStack[A] = EitherT[Eval, ShippingError, A]
    type WarningStack[A] = IorT[FatalErrorStack, Chain[CustomsWarning], A]
    type EventStack[A] = WriterT[WarningStack, Chain[LogRecord], A]
    type ShipStack[A] = StateT[EventStack, Ship, A]
    type EffectStack[A] = ReaderT[ShipStack, StarMap, A]

    given MonadThrow[FatalErrorStack] =
      summon[MonadError[FatalErrorStack, ShippingError]]
        .asInstanceOf[MonadThrow[FatalErrorStack]]

    given MonadThrow[EffectStack] =
      summon[MonadThrow[EffectStack]]

    val initialShip = Ship(100, "Ghost-01")
    val publicMap = StarMap(Map("Mars" -> Planet("Mars", 40)))
    val secretMap = StarMap(Map("Sector-42" -> Planet("Sector-42", 50)))

    given LoggerFactory[EffectStack] =
      DualStreamFactory.create[EffectStack](NoOpFactory[EffectStack])
    given Tracer[EffectStack] = Tracer.noop[EffectStack]

    val shipping = new ShippingService[EffectStack]
    val customs = new CustomsService[EffectStack]
    val processor = new OrderProcessor[EffectStack](shipping, customs)
    val secretOps = new SecretOps[EffectStack](processor)

    val mission = Handle[EffectStack, ShippingError].handleWith(
      secretOps.executeSecretMission(
        "Sector-42",
        "Medical Supplies",
        secretMap,
      ),
    ): error =>
      Handle[EffectStack, ShippingError].raise(error)

    val result =
      mission
        .run(publicMap)
        .run(initialShip)
        .run
        .value
        .value
        .value

    result match
      case Right(outcome) =>
        outcome match
          case Ior.Left(_) =>
            println("Ignoring warnings")
          case Ior.Right((logs, (finalShip, _))) =>
            checkShipStatus(finalShip)
            checkLogs(logs)
          case Ior.Both(warnings, (logs, (finalShip, _))) =>
            checkShipStatus(finalShip)
            checkLogs(logs)
      case Left(error) =>
        fail(s"Mission failed unexpectedly: $error")

  private def checkShipStatus(ship: Ship): Unit =
    assertEquals(ship.fuel, 95, "Ship should have consumed 5 fuel for Sector-42")

  private def checkLogs(logs: Chain[LogRecord]): Unit =
    val logMsgs = logs.toList.map(_.message)
    assert(logMsgs.exists(_.contains("***")), s"Logs were not redacted!")
    assert(!logMsgs.exists(_.contains("42")), "Raw numbers should not exist in logs")
