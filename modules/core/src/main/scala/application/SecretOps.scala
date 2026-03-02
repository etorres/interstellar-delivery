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
    // 1. LOCAL: Override the StarMap for this block only
    L.local {
      // 2. CENSOR: Apply the redaction function to all logs produced inside this block
      C.censor(processor.processOrder(planet, cargo)): logs =>
        logs.map(e => e.copy(msg = e.msg.replaceAll("\\d+", "XXX")))
      .void
    }(_ => secretMap)
