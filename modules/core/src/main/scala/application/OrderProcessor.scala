package es.eriktorr
package application

import domain.model.*
import domain.service.{CustomsService, ShippingService}

import cats.Monad
import cats.data.Chain
import cats.implicits.*
import cats.mtl.{Handle, Stateful, Tell}

@SuppressWarnings(Array("org.wartremover.warts.Any"))
final class OrderProcessor[F[_]: Monad](
    shipping: ShippingService[F],
    customs: CustomsService[F],
)(using
    S: Stateful[F, Ship],
    T: Tell[F, Chain[DeliveryEvent]],
    H: Handle[F, Chain[CustomsWarning]],
):
  def processOrder(
      planetName: String,
      cargo: String,
  ): F[Option[Ship]] =
    val program =
      for
        // 1. CHRONICLE: Check customs first
        _ <- customs.inspectCargo(cargo)

        // 2. ASK/STATEFUL/TELL: Run the delivery
        _ <- shipping.deliver(planetName)

        // 3. STATEFUL: Final check of the ship
        finalShip <- S.get
      yield finalShip

    // In a real app, you'd handle the 'confess' (Fatal Error)
    // from Chronicle here. For now, we return the ship if successful.
    H.handleWith(program.map(_.some)): errors =>
      T.tell(Chain(DeliveryEvent(s"Order Failed: ${errors.toList.map(_.message).mkString}"))) >>
        Option.empty[Ship].pure[F]
