package es.eriktorr
package infrastructure.persistence

import domain.model.Ship
import domain.service.ShipStore.ShipWithId

import doobie.implicits.*
import doobie.{Read, Write}

trait DoobieShipProtocol:
  given Read[ShipWithId] =
    Read[(Int, Ship)].map: (workerId, ship) =>
      (id = workerId, ship = ship)

  given Write[ShipWithId] =
    Write[(Int, Ship)].contramap: shipWithId =>
      (shipWithId.id, shipWithId.ship)
