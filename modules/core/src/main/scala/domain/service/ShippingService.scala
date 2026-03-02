package es.eriktorr
package domain.service

import domain.model.*

import cats.Monad
import cats.data.Chain
import cats.implicits.*
import cats.mtl.{Ask, Stateful, Tell}

@SuppressWarnings(Array("org.wartremover.warts.Any", "org.wartremover.warts.Throw"))
final class ShippingService[F[_]: Monad](using
    A: Ask[F, StarMap],
    S: Stateful[F, Ship],
    T: Tell[F, Chain[DeliveryEvent]],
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
      // 2. TELL: Record that we are starting
      _ <- T.tell(Chain(DeliveryEvent(s"Starting journey to ${planet.name}")))
      // 3. STATEFUL: Calculate fuel usage and update the ship
      _ <- S.modify: ship =>
        val fuelNeeded = planet.distanceToCore / 10
        ship.copy(fuel = ship.fuel - fuelNeeded)
      // 4. STATEFUL: Check current fuel level
      currentShip <- S.get
      _ <- T.tell(Chain(DeliveryEvent(s"Arrived! Remaining fuel: ${currentShip.fuel}")))
    yield ()
