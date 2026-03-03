package es.eriktorr

import domain.model.*
import domain.service.ShipStore

import cats.Monad
import cats.data.{EitherT, Kleisli}
import cats.effect.{IO, Resource, ResourceIO}
import cats.mtl.Stateful

@SuppressWarnings(Array("org.wartremover.warts.Any"))
trait InterstellarContext:
  // The Stack: EitherT (for Raise) -> Kleisli (for Ask) -> IO
  type Effect[A] = EitherT[Kleisli[IO, StarMap, *], String, A]

  final def dbStateful(
      id: Int,
      shipStore: ShipStore,
  ): Stateful[Effect, Ship] =
    new Stateful[Effect, Ship]:
      override def monad: Monad[Effect] = cats.Monad[Effect]
      override def get: Effect[Ship] =
        EitherT.liftF(Kleisli.liftF(shipStore.getShipBy(id)))
      override def set(ship: Ship): Effect[Unit] =
        EitherT.liftF(Kleisli.liftF(shipStore.updateShip(id, ship)))

  final def availableProcessors: ResourceIO[Int] =
    Resource.eval:
      IO.delay:
        Runtime.getRuntime.availableProcessors()
