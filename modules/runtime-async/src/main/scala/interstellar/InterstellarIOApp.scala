package es.eriktorr
package interstellar

import interstellar.domain.model.*
import interstellar.domain.services.ShippingService
import interstellar.domain.services.ShippingService.ShippingError
import interstellar.infrastructure.LogRecord

import cats.data.{Chain, EitherT}
import cats.effect.{IO, IOApp, Ref}
import cats.implicits.*
import cats.mtl.{Ask, Stateful, Tell}
import cats.{Functor, Monad}
import org.typelevel.log4cats.LoggerFactory
import org.typelevel.log4cats.noop.NoOpFactory
import org.typelevel.otel4s.trace.Tracer

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object InterstellarIOApp extends IOApp.Simple:
  // The Stack: EitherT (for Raise)
  private type Effect[A] = EitherT[IO, ShippingError, A]

  override def run: IO[Unit] =
    for
      // Setup initial concurrent state
      shipRef <- Ref[IO].of(Ship(500, "The IO-Voyager"))
      logRef <- Ref[IO].of(Chain.empty[LogRecord])

      // Initial Data
      map = StarMap(Map("Jupiter" -> Planet("Jupiter", 400)))

      // Define MTL Instances for our IO-based stack
      given Ask[Effect, StarMap] = Ask.const[Effect, StarMap](map)

      given Tell[Effect, Chain[LogRecord]] =
        new Tell[Effect, Chain[LogRecord]]:
          override def functor: Functor[Effect] = cats.Applicative[Effect]
          override def tell(log: Chain[LogRecord]): Effect[Unit] =
            EitherT.liftF(logRef.update(_ ++ log))

      given Stateful[Effect, Ship] =
        new Stateful[Effect, Ship]:
          override def monad: Monad[Effect] = cats.Monad[Effect]
          override def get: Effect[Ship] =
            EitherT.liftF(shipRef.get)
          override def set(ship: Ship): Effect[Unit] =
            EitherT.liftF(shipRef.set(ship))

      given LoggerFactory[Effect] = NoOpFactory[Effect]
      given Tracer[Effect] = Tracer.noop[IO].liftTo[Effect]

      // Raise is provided automatically by EitherT!

      // Initialize Services
      shipping = ShippingService[Effect]

      // Execute
      _ <- IO.println("Starting IO Mission...")
      _ <- shipping
        .deliver("Jupiter")
        .value
        .flatMap:
          case Left(error) =>
            IO.println(s"❌ Failed with error: $error")
          case Right(_) => IO.println("✅ Succeed!")

      // Results
      finalShip <- shipRef.get
      logs <- logRef.get
      _ <- IO.println(s"Mission Finished. Fuel: ${finalShip.fuel}")
      _ <- logs.traverse(e => IO.println(s"[LOG]: ${e.message}"))
    yield ()
