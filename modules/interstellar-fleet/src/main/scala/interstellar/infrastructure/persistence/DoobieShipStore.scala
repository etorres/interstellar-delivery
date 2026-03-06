package es.eriktorr
package interstellar.infrastructure.persistence

import interstellar.domain.models.Ship
import interstellar.repository.ShipStore
import interstellar.repository.ShipStore.ShipWithId

import cats.effect.IO
import doobie.implicits.*
import doobie.{ConnectionIO, Transactor}

final class DoobieShipStore(
    transactor: Transactor[IO],
) extends ShipStore
    with DoobieShipProtocol:
  override def createShip(
      id: Int,
      ship: Ship,
  ): IO[Unit] =
    sql"""|
          |INSERT INTO ships (id, name, fuel) 
          |VALUES ($id, ${ship.name}, ${ship.fuel})
          |""".stripMargin.update.run
      .transact(transactor)
      .void

  override def getShipBy(
      id: Int,
  ): IO[Ship] =
    sql"""|
          |SELECT fuel, name 
          |FROM ships 
          |WHERE id = $id
          |""".stripMargin
      .query[Ship]
      .unique
      .transact(transactor)

  override def list(
      maxResults: Int,
  ): IO[List[ShipWithId]] =
    sql"""|
          |SELECT id, fuel, name 
          |FROM ships
          |LIMIT $maxResults
          |""".stripMargin
      .query[ShipWithId]
      .to[List]
      .transact(transactor)

  override def updateShip(
      id: Int,
      ship: Ship,
  ): IO[Unit] =
    sql"""|
          |UPDATE ships
          |SET fuel = ${ship.fuel}
          |WHERE id = $id
          |""".stripMargin.update.run
      .transact(transactor)
      .void

object DoobieShipStore:
  val createShipsTable: ConnectionIO[Int] =
    sql"""|
          |CREATE TABLE IF NOT EXISTS ships (
          |  id INT PRIMARY KEY,
          |  name TEXT NOT NULL,
          |  fuel INT NOT NULL
          |)
          |""".stripMargin.update.run
