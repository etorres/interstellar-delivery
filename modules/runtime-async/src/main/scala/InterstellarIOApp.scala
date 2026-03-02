package es.eriktorr

import domain.model.*
import domain.service.ShippingService

import cats.data.{Chain, EitherT, Kleisli}
import cats.effect.{IO, IOApp, Ref}
import cats.implicits.*
import cats.mtl.{Ask, Stateful, Tell}
import cats.{Functor, Monad}

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object InterstellarIOApp extends IOApp.Simple:
  // The Stack: EitherT (for Raise) -> Kleisli (for Ask) -> IO
  private type Effect[A] = EitherT[Kleisli[IO, StarMap, *], String, A]

  override def run: IO[Unit] =
    for
      // Setup initial concurrent state
      shipRef <- Ref[IO].of(Ship(500, "The IO-Voyager"))
      logRef <- Ref[IO].of(Chain.empty[DeliveryEvent])

      // Initial Data
      map = StarMap(Map("Jupiter" -> Planet("Jupiter", 400)))

      // 2. Define MTL Instances for our IO-based stack
      given Ask[Effect, StarMap] = Ask.const[Effect, StarMap](map)

      given Tell[Effect, Chain[DeliveryEvent]] =
        new Tell[Effect, Chain[DeliveryEvent]]:
          override def functor: Functor[Effect] = cats.Applicative[Effect]
          override def tell(log: Chain[DeliveryEvent]): Effect[Unit] =
            EitherT.liftF(Kleisli.liftF(logRef.update(_ ++ log)))

      given Stateful[Effect, Ship] =
        new Stateful[Effect, Ship]:
          override def monad: Monad[Effect] = cats.Monad[Effect]
          override def get: Effect[Ship] =
            EitherT.liftF(Kleisli.liftF(shipRef.get))
          override def set(ship: Ship): Effect[Unit] =
            EitherT.liftF(Kleisli.liftF(shipRef.set(ship)))

      // Raise is provided automatically by EitherT!

      // 3. Initialize Services
      // Note: CustomsService still uses IorT for the logic,
      // but we can 'lift' it into our Effect stack.
      shipping = ShippingService[Effect]

      // 4. Execute
      _ <- IO.println("Starting IO Mission...")
      _ <- shipping
        .deliver("Jupiter")
        .value
        .run(map)
        .flatMap:
          case Left(error) =>
            IO.println(s"❌ Failed with error: $error")
          case Right(_) => IO.println("✅ Succeed!")

      // 5. Results
      finalShip <- shipRef.get
      logs <- logRef.get
      _ <- IO.println(s"Mission Finished. Fuel: ${finalShip.fuel}")
      _ <- logs.traverse(e => IO.println(s"[LOG]: ${e.msg}"))
    yield ()
