package es.eriktorr
package interstellar

import interstellar.domain.model.*
import interstellar.repository.ShipStore

import cats.data.Chain
import cats.effect.{IO, Ref, Resource, ResourceIO}
import cats.mtl.{Stateful, Tell}
import cats.{Applicative, Functor, Monad}

trait Context:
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

  final def eventCollector(
      eventsRef: Ref[IO, Chain[DeliveryEvent]],
  ): Tell[IO, Chain[DeliveryEvent]] =
    new Tell[IO, Chain[DeliveryEvent]]:
      override def functor: Functor[IO] =
        summon[Applicative[IO]]

      override def tell(event: Chain[DeliveryEvent]): IO[Unit] =
        eventsRef.update(_ ++ event)
