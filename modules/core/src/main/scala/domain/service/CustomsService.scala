package es.eriktorr
package domain.service

import domain.model.*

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
    then
      // STOP EVERYTHING
      C.confess(Chain(CustomsWarning("ILLEGAL CARGO DETECTED")))
    else if cargoType == "Unlicensed Space Grapes"
    then
      // LOG WARNING, BUT CONTINUE
      C.dictate(Chain(CustomsWarning("Minor smuggling: Grapes are unlicensed.")))
    else
      // ALL GOOD
      ().pure[F]
