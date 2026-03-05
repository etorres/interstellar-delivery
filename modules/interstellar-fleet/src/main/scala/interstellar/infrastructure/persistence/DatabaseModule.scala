package es.eriktorr
package interstellar.infrastructure.persistence

import interstellar.repository.ShipStore

import cats.effect.{IO, ResourceIO}
import doobie.h2.H2Transactor
import doobie.implicits.*
import doobie.{ExecutionContexts, Transactor}

object DatabaseModule:
  def make(poolSize: Int = 2): ResourceIO[ShipStore] =
    ExecutionContexts
      .fixedThreadPool[IO](poolSize)
      .flatMap: executionContext =>
        H2Transactor
          .newH2Transactor[IO](
            url = "jdbc:h2:mem:test;DB_CLOSE_DELAY=-1",
            user = "sa",
            pass = "",
            connectEC = executionContext,
          )
          .evalTap(initializeSchema)
          .map: transactor =>
            DoobieShipStore(transactor)

  private def initializeSchema(
      transactor: Transactor[IO],
  ) =
    DoobieShipStore.createShipsTable
      .transact(transactor)
      .void
