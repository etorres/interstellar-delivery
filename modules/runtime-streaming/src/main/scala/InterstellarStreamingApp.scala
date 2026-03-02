package es.eriktorr

import domain.model.*

import cats.effect.{IO, IOApp}
import cats.implicits.*
import fs2.Stream

import scala.concurrent.duration.DurationInt

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object InterstellarStreamingApp extends IOApp.Simple with InterstellarContext:
  override def run: IO[Unit] =
    createContext(3).flatMap:
      case (logRef, queue, registry, workers) =>
        for
          // The Producer: Create a stream of random orders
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

          // The Monitor: Periodically print the global fleet state
          monitor = Stream
            .awakeEvery[IO](5.seconds)
            .evalMap: _ =>
              for
                activeShips <- registry.get
                statuses <- activeShips.toList
                  .sortBy(_._1)
                  .traverse:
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

          // Execution: Combine Producer, Workers, and Monitor
          _ <- IO.println("Commencing interstellar operations...")
          _ <- Stream(
            producer,
            workers,
            monitor,
          ).parJoinUnbounded.compile.drain
        yield ()
