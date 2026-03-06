package es.eriktorr
package interstellar.services

import interstellar.domain.models.*
import interstellar.domain.models.ShippingError.{InsufficientFuel, UnreachablePlanet}

import cats.Monad
import cats.implicits.*
import cats.mtl.implicits.given
import cats.mtl.{Ask, Raise, Stateful}
import org.typelevel.log4cats.LoggerFactory
import org.typelevel.otel4s.Attribute
import org.typelevel.otel4s.trace.Tracer

@SuppressWarnings(Array("org.wartremover.warts.Any"))
final class ShippingService[F[_]: {LoggerFactory, Monad, Tracer}](using
    A: Ask[F, StarMap],
    S: Stateful[F, Ship],
):
  private val logger = LoggerFactory[F].getLogger

  def deliver(
      planetName: String,
  )(using Raise[F, ShippingError]): F[Unit] =
    Tracer[F]
      .span("shipping.deliver")
      .use: span =>
        for
          starMap <- A.ask
          planet <- starMap.planets.get(planetName) match
            case Some(planet) => planet.pure[F]
            case None => UnreachablePlanet(planetName).raise[F, Planet]

          currentShip <- S.get
          _ <- logger.info(deliveryContext(currentShip, planet))(
            "Initiating warp",
          )

          fuelNeeded = planet.distanceToCore / 10
          _ <- (currentShip.fuel < fuelNeeded)
            .pure[F]
            .ifM(
              ifTrue = InsufficientFuel(planet.name, currentShip.name).raise[F, Unit],
              ifFalse = S.modify(_.copy(fuel = currentShip.fuel - fuelNeeded)),
            )

          newShip <- S.get
          _ <- span.addAttribute(Attribute("delivery.status", "success"))
          _ <- logger.info(deliveryContext(newShip, planet))(
            s"Delivery complete! Remaining fuel: ${newShip.fuel}",
          )
        yield ()

  private def deliveryContext(
      ship: Ship,
      planet: Planet,
  ) =
    Map(
      "ship.name" -> ship.name,
      "target" -> planet.name,
    )
