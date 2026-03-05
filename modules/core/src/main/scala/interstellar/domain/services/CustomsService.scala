package es.eriktorr
package interstellar.domain.services

import interstellar.domain.model.*

import cats.Monad
import cats.data.Chain
import cats.implicits.*
import cats.mtl.Chronicle

final class CustomsService[F[_]: Monad](using
    C: Chronicle[F, Chain[CustomsWarning]],
):
  def inspectCargo(
      cargoType: String,
  ): F[Unit] =
    if cargoType == "Plutonium"
    then C.confess(Chain(CustomsWarning("ILLEGAL CARGO DETECTED")))
    else if cargoType == "Unlicensed Space Grapes"
    then C.dictate(Chain(CustomsWarning("Minor smuggling: Grapes are unlicensed.")))
    else ().pure[F]
