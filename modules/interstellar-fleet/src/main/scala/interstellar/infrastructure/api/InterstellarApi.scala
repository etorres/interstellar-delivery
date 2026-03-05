package es.eriktorr
package interstellar.infrastructure.api

import interstellar.domain.model.Order
import interstellar.repository.ShipStore

import cats.effect.IO
import cats.effect.std.Queue
import cats.implicits.*
import io.circe.Json
import org.http4s.circe.CirceEntityCodec.given
import org.http4s.dsl.io.*
import org.http4s.{HttpRoutes, QueryParamDecoder}
import org.typelevel.log4cats.LoggerFactory
import org.typelevel.otel4s.Attribute
import org.typelevel.otel4s.trace.Tracer

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object InterstellarApi:
  def routes(
      queue: Queue[IO, Order],
      shipStore: ShipStore,
  )(using
      T: Tracer[IO],
      L: LoggerFactory[IO],
  ): HttpRoutes[IO] =
    val logger = LoggerFactory[IO].getLogger
    HttpRoutes.of[IO]:
      case request @ POST -> Root / "order" =>
        for
          json <- request.as[Json]
          enrichedJson = json.deepMerge(
            Json.obj("retries" -> Json.fromInt(3)),
          )
          order <- enrichedJson.as[Order].liftTo[IO]
          _ <- T
            .span("api.receive-order")
            .use: span =>
              for
                _ <- span.addAttribute(Attribute("order.planet", order.planetName))
                _ <- logger.info(Map("planet" -> order.planetName))("Received new delivery request")
                _ <- queue.offer(order)
              yield ()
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
                case (_, ship) =>
                  ship.name -> ship.fuel
              .toMap
          response <- Ok(
            FleetStatus(
              status = statusMap,
              limit = maybeLimit,
            ),
          )
        yield response

  private object Limit extends OptionalQueryParamDecoderMatcher[Int]("limit")
