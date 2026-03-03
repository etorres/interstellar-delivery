package es.eriktorr
package api

import domain.model.*
import domain.service.ShipStore

import cats.effect.IO
import cats.effect.std.Queue
import cats.implicits.*
import org.http4s.circe.CirceEntityCodec.given
import org.http4s.dsl.io.*
import org.http4s.{HttpRoutes, QueryParamDecoder}

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object InterstellarApi:
  def routes(
      queue: Queue[IO, Order],
      shipStore: ShipStore,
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

      case GET -> Root / "fleet" :? Limit(maybeLimit) =>
        for
          maxResults = maybeLimit.getOrElse(10)
          activeShips <- shipStore.list(maxResults)
          statusMap =
            activeShips
              .sortBy(_.id)
              .map:
                case (workerId, ship) =>
                  workerId.toString -> ship.fuel
              .toMap
          response <- Ok(
            FleetStatus(
              status = statusMap,
              limit = maybeLimit,
            ),
          )
        yield response

  private object Limit extends OptionalQueryParamDecoderMatcher[Int]("limit")
