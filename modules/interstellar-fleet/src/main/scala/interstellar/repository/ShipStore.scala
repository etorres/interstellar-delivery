package es.eriktorr
package interstellar.repository

import interstellar.domain.models.Ship
import interstellar.repository.ShipStore.ShipWithId

import cats.effect.IO

trait ShipStore:
  def createShip(
      id: Int,
      ship: Ship,
  ): IO[Unit]

  def getShipBy(id: Int): IO[Ship]

  def list(maxResults: Int): IO[List[ShipWithId]]

  def updateShip(
      id: Int,
      ship: Ship,
  ): IO[Unit]

object ShipStore:
  type ShipWithId = (
      id: Int,
      ship: Ship,
  )
