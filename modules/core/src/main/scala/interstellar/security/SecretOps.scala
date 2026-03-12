package es.eriktorr
package interstellar.security

import interstellar.domain.models.*
import interstellar.infrastructure.LogRecord
import interstellar.services.OrderProcessor

import cats.data.Chain
import cats.implicits.*
import cats.mtl.{Censor, Handle, Local, Raise}
import cats.MonadThrow

final class SecretOps[F[_]: MonadThrow](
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
    val supervisedAction =
      C.censor {
        Handle
          .allow[ShippingError]:
            processor
              .processOrder(planet, cargo)
              .as(none[ShippingError])
          .rescue: error =>
            error.some.pure[F]
      } { logs =>
        logs.map: log =>
          // Redact all digits in message and context values to hide sensitive coordinates/IDs
          log.copy(
            message = redactDigits(log.message),
            context = log.context.map: (key, value) =>
              key -> redactDigits(value),
          )
      }.flatMap:
        case Some(error) => R.raise[ShippingError, Unit](error)
        case None => ().pure[F]

    L.local(supervisedAction)(_ => secretMap)

  private def redactDigits(
      value: String,
  ): String =
    value.replaceAll("\\d+", "***")
