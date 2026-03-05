package es.eriktorr
package interstellar.application

import interstellar.application.OrderProcessor
import interstellar.domain.model.*
import interstellar.domain.services.ShippingService.ShippingError
import interstellar.infrastructure.LogRecord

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
