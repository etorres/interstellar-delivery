package es.eriktorr
package interstellar.security

import interstellar.domain.models.*
import interstellar.infrastructure.LogRecord
import interstellar.services.OrderProcessor

import cats.Monad
import cats.data.Chain
import cats.implicits.*
import cats.mtl.{Censor, Local, Raise}

final class SecretOps[F[_]: Monad](
    processor: OrderProcessor[F],
)(using
    L: Local[F, StarMap],
    C: Censor[F, Chain[LogRecord]],
):
  def executeSecretMission(
      planet: String,
      cargo: String,
      secretMap: StarMap,
  )(using Raise[F, ShippingError]): F[Unit] =
    L.local {
      C.censor(processor.processOrder(planet, cargo)): logs =>
        logs.map: log =>
          // Redact all digits in the log message to hide sensitive coordinates/IDs
          log.copy(message = log.message.replaceAll("\\d+", "***"))
      .void
    }(_ => secretMap)
