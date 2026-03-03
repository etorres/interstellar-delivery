package es.eriktorr

import api.InterstellarApi
import domain.model.*
import domain.service.ShippingService
import infrastructure.persistence.DatabaseModule

import cats.Functor
import cats.data.{Chain, EitherT, Kleisli}
import cats.effect.std.Queue
import cats.effect.{IO, IOApp, Ref}
import cats.implicits.*
import cats.mtl.{Ask, Stateful, Tell}
import com.comcast.ip4s.{host, port}
import fs2.Stream
import org.http4s.ember.server.EmberServerBuilder

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object InterstellarServerApp extends IOApp.Simple with InterstellarContext:
  override def run: IO[Unit] =
    availableProcessors
      .flatMap(DatabaseModule.make)
      .use: shipStore =>
        for
          // A. Setup Shared Concurrent State
          queue <- Queue.bounded[IO, Order](10)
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
          // Shared Log Capability
          given Tell[Effect, Chain[DeliveryEvent]] =
            new Tell[Effect, Chain[DeliveryEvent]]:
              override def functor: Functor[Effect] = cats.Applicative[Effect]
              override def tell(log: Chain[DeliveryEvent]): Effect[Unit] =
                EitherT.liftF(Kleisli.liftF(logRef.update(_ ++ log)))

          // D. Worker Provisioning with Persistence
          // Bridges the FS2 stream to the MTL logic
          shipWorker = (workerId: Int) =>
            Stream
              .emit(Ship(200, s"Fleet-Voyager-$workerId"))
              .covary[IO]
              .evalTap(shipStore.createShip(workerId, _))
              .evalMap(Ref[IO].of)
              .flatMap: cache =>
                // Persistent State
                given Stateful[Effect, Ship] = cachedStateful(workerId, shipStore, cache)

                // Implicit Ask (Local) and Raise (Contextual)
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

          workers = Stream.range(1, 4).map(shipWorker).parJoinUnbounded

          // E. Define the HTTP Server
          server =
            EmberServerBuilder
              .default[IO]
              .withHost(host"0.0.0.0")
              .withPort(port"8080")
              .withHttpApp(InterstellarApi.routes(queue, shipStore).orNotFound)
              .build

          // F. Run everything
          _ <- server.use: _ =>
            IO.println("🚀 CONTROL TOWER ONLINE at http://localhost:8080") >>
              workers.compile.drain
        yield ()
