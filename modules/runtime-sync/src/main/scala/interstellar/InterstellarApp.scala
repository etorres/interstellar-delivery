package es.eriktorr
package interstellar

import interstellar.domain.models.*
import interstellar.infrastructure.{DualStreamFactory, LogRecord}
import interstellar.security.SecretOps
import interstellar.services.{CustomsService, OrderProcessor, ShippingService}

import cats.{Eval, MonadError, MonadThrow}
import cats.data.*
import cats.mtl.Handle
import cats.mtl.Handle.handleKleisli
import org.typelevel.log4cats.LoggerFactory
import org.typelevel.log4cats.noop.NoOpFactory
import org.typelevel.otel4s.trace.Tracer

@SuppressWarnings(Array("org.wartremover.warts.Any", "org.wartremover.warts.AsInstanceOf"))
object InterstellarApp:
  // The Stack:
  // 1. The fatal errors
  private type FatalErrorStack[A] = EitherT[Eval, ShippingError, A]

  // 2. Customs warnings that don't stop the ship
  private type WarningStack[A] = IorT[FatalErrorStack, Chain[CustomsWarning], A]

  // 3. Event logging
  private type EventStack[A] = WriterT[WarningStack, Chain[LogRecord], A]

  // 4. Ship state
  private type ShipStack[A] = StateT[EventStack, Ship, A]

  // 5. The environment handles the StarMap
  private type EffectStack[A] = ReaderT[ShipStack, StarMap, A]

  private given MonadThrow[FatalErrorStack] =
    summon[MonadError[FatalErrorStack, ShippingError]]
      .asInstanceOf[MonadThrow[FatalErrorStack]]

  private given MonadThrow[EffectStack] =
    summon[MonadThrow[EffectStack]]

  def run(): Unit =
    given LoggerFactory[EffectStack] =
      DualStreamFactory.create[EffectStack](NoOpFactory[EffectStack])
    given Tracer[EffectStack] = Tracer.noop[EffectStack]

    // 1. Instantiate the Services
    // Because of cats-mtl, these services don't care about the stack above!
    val customs = CustomsService[EffectStack]
    val shipping = ShippingService[EffectStack]
    val processor = OrderProcessor[EffectStack](shipping, customs)
    val secretOps = SecretOps[EffectStack](processor)

    // 2. Setup initial data
    val publicMap = StarMap(Map("Mars" -> Planet("Mars", 100)))
    val secretMap = StarMap(Map("Base-X" -> Planet("Base-X", 500)))
    val myShip = Ship(fuel = 1000, name = "The Ghost")

    // 3. Run the Program
    // We peel back the layers in reverse order of the stack
    val program = Handle[EffectStack, ShippingError].handleWith(
      secretOps.executeSecretMission(
        "Base-X",
        "Unlicensed Space Grapes",
        secretMap,
      ),
    ): error =>
      Handle[EffectStack, ShippingError].raise(error)

    val result =
      program
        .run(publicMap)
        .run(myShip)
        .run
        .value
        .value
        .value

    // 4. Inspect the results
    result match
      case Left(error) =>
        println(s"CRITICAL FAILURE: $error")
      case Right(outcome) =>
        println("--- MISSION DEBRIEF ---")
        outcome match
          case Ior.Left(warnings) =>
            println(
              s"CRITICAL FAILURE: ${warnings.toList.map(_.message).mkString("[", ",", "]")}",
            )
          case Ior.Right((logs, (finalShip, _))) =>
            println(s"SUCCESS: Mission Accomplished for ${finalShip.name}")
            printLogs(logs)
            printShipStatus(finalShip)
          case Ior.Both(warnings, (logs, (finalShip, _))) =>
            println(
              s"SUCCESS WITH WARNINGS: ${warnings.toList.map(_.message).mkString("[", ",", "]")}",
            )
            printLogs(logs)
            printShipStatus(finalShip)

  private def printLogs(
      events: Chain[LogRecord],
  ): Unit =
    println("\n--- REDACTED LOGS ---")
    events.toList.foreach(log => println(log.message))

  private def printShipStatus(ship: Ship): Unit =
    println(s"\n--- FINAL SHIP STATUS ---")
    println(s"Fuel remaining: ${ship.fuel}")
