package es.eriktorr
package api

import domain.model.*

import cats.effect.std.Queue
import cats.effect.{IO, Ref}
import cats.implicits.*
import org.http4s.HttpRoutes
import org.http4s.circe.CirceEntityCodec.given
import org.http4s.dsl.io.*

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object InterstellarApi:
  def routes(
      queue: Queue[IO, Order],
      registry: Ref[IO, Map[Int, Ref[IO, Ship]]],
  ): HttpRoutes[IO] =
    HttpRoutes.of[IO]:
      case request @ POST -> Root / "order" =>
        for
          order <- request.as[Order]
          _ <- queue.offer(order)
          _ <- IO.println(s"📡 API: Received order for ${order.planetName}")
          response <- Ok(
            Map(
              "status" -> "Accepted",
              "message" -> s"Order for ${order.planetName} dispatched to fleet.",
            ),
          )
        yield response

      case GET -> Root / "fleet" =>
        for
          activeShips <- registry.get
          statusMap <-
            activeShips.toList
              .traverse:
                case (workerId, shipRef) =>
                  shipRef.get.map: ship =>
                    workerId.toString -> ship.fuel
              .map(_.toMap)
          response <- Ok(statusMap)
        yield response
