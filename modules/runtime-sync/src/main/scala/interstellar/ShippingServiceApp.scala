package es.eriktorr
package interstellar

import interstellar.domain.model.*
import interstellar.domain.services.ShippingService
import interstellar.domain.services.ShippingService.ShippingError

import cats.Eval
import cats.data.*
import cats.mtl.Handle
import cats.mtl.Handle.handleKleisli
import org.typelevel.log4cats.LoggerFactory
import org.typelevel.log4cats.noop.NoOpFactory
import org.typelevel.otel4s.trace.Tracer

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object ShippingServiceApp:
  // Our Monad Stack
  // Building from the inside out:
  // 1. The Error Layer (replaces IO's native error handling in a pure world)
  private type ErrorLayer[A] = EitherT[Eval, ShippingError, A]

  // 2. The State Layer (Ship)
  private type StateLayer[A] = StateT[ErrorLayer, Ship, A]

  // 3. The Environment Layer (StarMap)
  private type EffectStack[A] = ReaderT[StateLayer, StarMap, A]

  def run(): Unit =
    val initialMap = StarMap(Map("Mars" -> Planet("Mars", 100)))
    val initialShip = Ship(fuel = 50, name = "The Millennium Scalpel")

    given LoggerFactory[EffectStack] = NoOpFactory[EffectStack]
    given Tracer[EffectStack] = Tracer.noop[EffectStack]

    val service = ShippingService[EffectStack]

    val program: EffectStack[Unit] =
      Handle[EffectStack, ShippingError].handleWith(service.deliver("Mars")): error =>
        Handle[EffectStack, ShippingError].raise(error)

    val result = program
      .run(initialMap)
      .run(initialShip)
      .value
      .value

    result match
      case Left(error) =>
        println("Something went wrong!")
      case Right((finalShip, _)) =>
        println(s"--- FINAL SHIP STATE ---")
        println(finalShip)
