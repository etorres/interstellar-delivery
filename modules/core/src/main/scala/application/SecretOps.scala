package es.eriktorr
package application

import domain.model.*

import cats.Monad
import cats.data.Chain
import cats.implicits.*
import cats.mtl.{Censor, Local}

final class SecretOps[F[_]: Monad](
    processor: OrderProcessor[F],
)(using
    L: Local[F, StarMap],
    C: Censor[F, Chain[DeliveryEvent]],
):
  def executeSecretMission(
      planet: String,
      cargo: String,
      secretMap: StarMap,
  ): F[Unit] =
    L.local {
      C.censor(processor.processOrder(planet, cargo)): logs =>
        logs.map: deliveryEvent =>
          deliveryEvent.copy(msg = deliveryEvent.msg.replaceAll("\\d+", "***"))
      .void
    }(_ => secretMap)
