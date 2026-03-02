package es.eriktorr
package domain.service

import domain.model.*

import cats.Monad
import cats.data.Chain
import cats.implicits.*
import cats.mtl.{Ask, Raise, Stateful, Tell}

@SuppressWarnings(Array("org.wartremover.warts.Any", "org.wartremover.warts.Throw"))
final class ShippingService[F[_]: Monad](using
    A: Ask[F, StarMap],
    S: Stateful[F, Ship],
    T: Tell[F, Chain[DeliveryEvent]],
    R: Raise[F, String],
):
  def deliver(
      planetName: String,
  ): F[Unit] =
    for
      // 1. ASK: Get the map to find the destination
      map <- A.ask
      planet <- map.planets.get(planetName) match
        case Some(planet) => planet.pure[F]
        case None => throw Exception(s"Planet $planetName not in map!")

      // 2. RAISE: Check current fuel level BEFORE moving
      currentShip <- S.get
      fuelNeeded = planet.distanceToCore / 10
      _ <-
        R.raise(s"CRITICAL: ${currentShip.name} has insufficient fuel for ${planet.name}!")
          .whenA(currentShip.fuel < fuelNeeded)

      // 3. TELL: Record that we are starting
      _ <- T.tell(Chain(DeliveryEvent(s"Starting journey to ${planet.name}")))

      // 4. STATEFUL: Update the ship
      _ <- S.modify: ship =>
        ship.copy(fuel = ship.fuel - fuelNeeded)

      // 4. TELL: Record that we arrived
      _ <- T.tell(
        Chain(
          DeliveryEvent(
            s"${currentShip.name} successfully reached ${planet.name}! Remaining fuel: ${currentShip.fuel}",
          ),
        ),
      )
    yield ()
