package es.eriktorr

import domain.model.*
import domain.service.ShippingService

import cats.data.{Chain, EitherT, Kleisli}
import cats.effect.std.Queue
import cats.effect.{IO, IOApp, Ref}
import cats.implicits.*
import cats.mtl.{Ask, Raise, Stateful, Tell}
import cats.{Functor, Monad}
import fs2.Stream

import scala.concurrent.duration.DurationInt

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object InterstellarStreamingApp extends IOApp.Simple:
  // The Stack: EitherT (for Raise) -> Kleisli (for Ask) -> IO
  private type Effect[A] = EitherT[Kleisli[IO, StarMap, *], String, A]

  override def run: IO[Unit] =
    for
      // A. Setup Shared Concurrent State
      queue <- Queue.bounded[IO, Order](10)
      logRef <- Ref[IO].of(Chain.empty[DeliveryEvent])
      registry <- Ref[IO].of(Map.empty[Int, Ref[IO, Ship]])

      // B. Static Configuration (The Environment)
      map = StarMap(
        Map(
          "Jupiter" -> Planet("Jupiter", 400),
          "Mars" -> Planet("Mars", 100),
          "Saturn" -> Planet("Saturn", 800),
        ),
      )

      // C. Define MTL Instances for our Effect stack (The Bridge)
      // Shared Log Capability
      given Tell[Effect, Chain[DeliveryEvent]] =
        new Tell[Effect, Chain[DeliveryEvent]]:
          override def functor: Functor[Effect] = cats.Applicative[Effect]
          override def tell(log: Chain[DeliveryEvent]): Effect[Unit] =
            EitherT.liftF(Kleisli.liftF(logRef.update(_ ++ log)))

      // D. Worker Provisioning with Registration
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

      // E. The Producer: Create a stream of random orders
      producer =
        Stream
          .iterate(1)(_ + 1)
          .evalMap: producerId =>
            val target =
              if producerId % 3 == 0 then "Jupiter"
              else if producerId % 3 == 1 then "Mars"
              else "Saturn"
            val order = Order(target, "Interstellar Supplies")
            queue.offer(order)
          .metered(1.second)

      // F. The Monitor: Periodically print the global fleet state
      monitor = Stream
        .awakeEvery[IO](5.seconds)
        .evalMap: _ =>
          for
            activeShips <- registry.get
            statuses <- activeShips.toList.traverse:
              case (workerId, shipRef) =>
                shipRef.get.map: ship =>
                  s"Fleet-Voyager-$workerId: ${ship.fuel}"
            logs <- logRef.get
            _ <- IO.println(
              s"""
                 |--- FLEET STATUS ---
                 |--- FUEL REMAINING: ${statuses.mkString(" | ")} ---
                 |--- RECENT LOG: ${logs.lastOption.map(_.msg).getOrElse("No logs")} ---
                 |""".stripMargin,
            )
          yield ()

      // G. Execution: Combine Producer, Workers, and Monitor
      _ <- IO.println("Commencing interstellar operations...")
      _ <- Stream(
        producer,
        shipWorker(1),
        shipWorker(2),
        shipWorker(3),
        monitor,
      ).parJoinUnbounded.compile.drain
    yield ()

  final private case class Order(
      planetName: String,
      cargo: String,
  )
