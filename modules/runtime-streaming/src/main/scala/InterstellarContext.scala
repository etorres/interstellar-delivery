package es.eriktorr

import domain.model.*
import domain.service.ShippingService

import cats.data.{Chain, EitherT, Kleisli}
import cats.effect.std.Queue
import cats.effect.{IO, Ref}
import cats.mtl.{Ask, Stateful, Tell}
import cats.{Functor, Monad}
import fs2.Stream

@SuppressWarnings(Array("org.wartremover.warts.Any"))
trait InterstellarContext:
  // The Stack: EitherT (for Raise) -> Kleisli (for Ask) -> IO
  type Effect[A] = EitherT[Kleisli[IO, StarMap, *], String, A]

  type Context = (
      logRef: Ref[IO, Chain[DeliveryEvent]],
      queue: Queue[IO, Order],
      registry: Ref[IO, Map[Int, Ref[IO, Ship]]],
      workers: Stream[IO, Unit],
  )

  final def createContext(
      numWorkers: Int,
  ): IO[Context] =
    for
      // Setup Shared Concurrent State
      queue <- Queue.bounded[IO, Order](10)
      registry <- Ref[IO].of(Map.empty[Int, Ref[IO, Ship]])
      logRef <- Ref[IO].of(Chain.empty[DeliveryEvent])

      // Static Configuration (The Environment)
      map = StarMap(
        Map(
          "Jupiter" -> Planet("Jupiter", 400),
          "Mars" -> Planet("Mars", 100),
          "Saturn" -> Planet("Saturn", 800),
        ),
      )

      // Define MTL Instances for our Effect stack (The Bridge)
      // Shared Log Capability
      given Tell[Effect, Chain[DeliveryEvent]] =
        new Tell[Effect, Chain[DeliveryEvent]]:
          override def functor: Functor[Effect] = cats.Applicative[Effect]
          override def tell(log: Chain[DeliveryEvent]): Effect[Unit] =
            EitherT.liftF(Kleisli.liftF(logRef.update(_ ++ log)))

      // Worker Provisioning with Registration
      // Bridges the FS2 stream to the MTL logic
      shipWorker = (workerId: Int) =>
        Stream
          .eval(Ref[IO].of(Ship(200, s"Fleet-Voyager-$workerId")))
          .flatMap: shipRef =>
            // Register this ship so the monitor can see it
            Stream.eval(registry.update(_ + (workerId -> shipRef))) >> {
              // Local Stateful Instance: Tied specifically to this worker's Ref
              given Stateful[Effect, Ship] =
                new Stateful[Effect, Ship]:
                  override def monad: Monad[Effect] = cats.Monad[Effect]
                  override def get: Effect[Ship] =
                    EitherT.liftF(Kleisli.liftF(shipRef.get))
                  override def set(ship: Ship): Effect[Unit] =
                    EitherT.liftF(Kleisli.liftF(shipRef.set(ship)))

              // Implicit Ask (Global) and Raise (Contextual)
              given Ask[Effect, StarMap] = Ask.const[Effect, StarMap](map)

              // Initialize services
              val shippingService = ShippingService[Effect]

              Stream
                .fromQueueUnterminated(queue)
                .evalMap: order =>
                  IO.println(s"Worker $workerId: Attempting ${order.planetName}...") >>
                    shippingService
                      .deliver(order.planetName)
                      .value
                      .run(map)
                      .flatMap:
                        case Left(error) =>
                          IO.println(s"❌ Worker $workerId ERROR: $error")
                        case Right(_) =>
                          IO.println(s"✅ Worker $workerId: Finished ${order.planetName}.")
            }

      // Create one worker per ship
      workers = Stream
        .range(1, numWorkers + 1)
        .map(shipWorker)
        .parJoinUnbounded
    yield (logRef, queue, registry, workers)
