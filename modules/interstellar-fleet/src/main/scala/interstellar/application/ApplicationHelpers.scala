package es.eriktorr
package interstellar.application

import interstellar.domain.models.Ship
import interstellar.repository.ShipStore

import cats.Monad
import cats.effect.{IO, Ref, Resource, ResourceIO}
import cats.mtl.Stateful

trait ApplicationHelpers:
  final def availableProcessors: ResourceIO[Int] =
    Resource.eval(
      IO.delay(
        Runtime.getRuntime.availableProcessors(),
      ),
    )

  final def cachedStateful(
      id: Int,
      shipStore: ShipStore,
      cache: Ref[IO, Ship],
  ): Stateful[IO, Ship] =
    new Stateful[IO, Ship]:
      override def monad: Monad[IO] =
        summon[Monad[IO]]

      override def get: IO[Ship] = cache.get

      override def set(ship: Ship): IO[Unit] =
        cache.set(ship) <*
          shipStore.updateShip(id, ship).start
