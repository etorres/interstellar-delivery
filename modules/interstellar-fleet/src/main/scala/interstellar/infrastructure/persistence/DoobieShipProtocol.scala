package es.eriktorr
package interstellar.infrastructure.persistence

import interstellar.domain.models.Ship
import interstellar.repository.ShipStore.ShipWithId

import doobie.implicits.*
import doobie.{Read, Write}

trait DoobieShipProtocol:
  given Read[ShipWithId] =
    Read[(Int, Ship)].map: (workerId, ship) =>
      (id = workerId, ship = ship)

  given Write[ShipWithId] =
    Write[(Int, Ship)].contramap: shipWithId =>
      (shipWithId.id, shipWithId.ship)
