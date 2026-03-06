package es.eriktorr
package interstellar.security

import interstellar.domain.models.*
import interstellar.infrastructure.LogRecord
import interstellar.services.OrderProcessor

import cats.data.Chain
import cats.implicits.*
import cats.mtl.{Censor, Handle, Local, Raise}
import cats.{Monad, MonadThrow}

final class SecretOps[F[_]: {MonadThrow, Monad}](
    processor: OrderProcessor[F],
)(using
    L: Local[F, StarMap],
    C: Censor[F, Chain[LogRecord]],
):
  def executeSecretMission(
      planet: String,
      cargo: String,
      secretMap: StarMap,
  )(using R: Raise[F, ShippingError]): F[Unit] =
    L.local {
      val supervisedAction =
        Handle
          .allow[ShippingError]:
            processor.processOrder(planet, cargo).as(none[ShippingError])
          .rescue: error =>
            error.some.pure[F]

      C.censor(supervisedAction): logs =>
        logs.map: log =>
          // Redact all digits in the log message to hide sensitive coordinates/IDs
          log.copy(message = log.message.replaceAll("\\d+", "***"))
      .flatMap:
          case Some(error) => R.raise[ShippingError, Unit](error)
          case None => ().pure[F]
    }(_ => secretMap)
