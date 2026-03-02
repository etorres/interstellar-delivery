package es.eriktorr

import domain.model.*
import domain.service.ShippingService

import cats.data.{Chain, Kleisli}
import cats.effect.std.Queue
import cats.effect.{IO, IOApp, Ref}
import cats.implicits.*
import cats.mtl.{Ask, Stateful, Tell}
import cats.{Functor, Monad}
import fs2.Stream

import scala.concurrent.duration.DurationInt

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object InterstellarStreamingApp extends IOApp.Simple:
  // Our Monad Stack: Kleisli (Reader) over IO
  final private type Effect[A] = Kleisli[IO, StarMap, A]

  override def run: IO[Unit] =
    for
      // A. Setup Shared Concurrent State
      queue <- Queue.bounded[IO, Order](10)
      shipRef <- Ref[IO].of(Ship(2000, "Fleet-Voyager-1"))
      logRef <- Ref[IO].of(Chain.empty[DeliveryEvent])

      // B. Static Configuration (The Environment)
      map = StarMap(
        Map(
          "Jupiter" -> Planet("Jupiter", 400),
          "Mars" -> Planet("Mars", 100),
          "Saturn" -> Planet("Saturn", 800),
        ),
      )

      // C. Define MTL Instances for our Effect stack (The Bridge)
      given Ask[Effect, StarMap] = Ask.const[Effect, StarMap](map)

      given Tell[Effect, Chain[DeliveryEvent]] =
        new Tell[Effect, Chain[DeliveryEvent]]:
          override def functor: Functor[Effect] = cats.Applicative[Effect]
          override def tell(log: Chain[DeliveryEvent]): Effect[Unit] =
            Kleisli.liftF(logRef.update(_ ++ log))

      given Stateful[Effect, Ship] =
        new Stateful[Effect, Ship]:
          override def monad: Monad[Effect] = cats.Monad[Effect]
          override def get: Effect[Ship] = Kleisli.liftF(shipRef.get)
          override def set(ship: Ship): Effect[Unit] =
            Kleisli.liftF(shipRef.set(ship))

      // D. Initialize Services
      shippingService = ShippingService[Effect]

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

      // H. Execution: Combine Producer, Workers, and Monitor
      _ <- IO.println("Commencing interstellar operations...")
      _ <- Stream(
        producer,
        shipWorker(map, queue, shippingService, 1),
        shipWorker(map, queue, shippingService, 2),
        shipWorker(map, queue, shippingService, 3),
        monitor(logRef, shipRef),
      ).parJoinUnbounded.compile.drain
    yield ()

  // F. The Worker: Bridges the FS2 stream to the MTL logic
  private def shipWorker(
      map: StarMap,
      queue: Queue[IO, Order],
      shippingService: ShippingService[Effect],
      workerId: Int,
  ): Stream[IO, Unit] =
    Stream
      .fromQueueUnterminated(queue)
      .evalMap: order =>
        IO.println(s"Worker $workerId: Processing ${order.planetName}...") >>
          // Execute the MTL service by 'running' the Kleisli with our map
          shippingService.deliver(order.planetName).run(map) >>
          IO.println(s"Worker $workerId: Finished ${order.planetName}.")

  // G. The Monitor: Periodically print the global fleet state
  private def monitor(
      logRef: Ref[IO, Chain[DeliveryEvent]],
      shipRef: Ref[IO, Ship],
  ): Stream[IO, Unit] =
    Stream
      .awakeEvery[IO](5.seconds)
      .evalMap: _ =>
        for
          ship <- shipRef.get
          logs <- logRef.get
          _ <- IO.println(s"\n--- FLEET STATUS: ${ship.fuel} fuel remaining ---")
          _ <- IO.println(
            s"--- RECENT LOG: ${logs.lastOption.map(_.msg).getOrElse("No logs")} ---\n",
          )
        yield ()

  final private case class Order(
      planetName: String,
      cargo: String,
  )
