package es.eriktorr
package interstellar.services

import interstellar.domain.models.*

import cats.Monad
import cats.data.Chain
import cats.implicits.*
import cats.mtl.Chronicle

trait CustomsService[F[_]]:
  def inspectCargo(cargoType: String): F[Unit]

object CustomsService:
  def apply[F[_]: Monad](using
      C: Chronicle[F, Chain[CustomsWarning]],
  ): CustomsService[F] =
    new CustomsService[F]():
      override def inspectCargo(
          cargoType: String,
      ): F[Unit] =
        if cargoType == "Plutonium"
        then C.confess(Chain(CustomsWarning("ILLEGAL CARGO DETECTED")))
        else if cargoType == "Unlicensed Space Grapes"
        then C.dictate(Chain(CustomsWarning("Minor smuggling: Grapes are unlicensed.")))
        else ().pure[F]
