package es.eriktorr
package interstellar.application

import interstellar.domain.model.*
import interstellar.domain.services.ShippingService.ShippingError
import interstellar.domain.services.{CustomsService, ShippingService}

import cats.Monad
import cats.data.Chain
import cats.implicits.*
import cats.mtl.{Handle, Raise, Stateful, Tell}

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
  )(using Raise[F, ShippingError]): F[Option[Ship]] =
    val program =
      for
        _ <- customs.inspectCargo(cargo)
        _ <- shipping.deliver(planetName)
        finalShip <- S.get
      yield finalShip

    // In a real app, you'd handle the 'confess' (Fatal Error)
    // from Chronicle here. For now, we return the ship if successful.
    H.handleWith(program.map(_.some)): errors =>
      T.tell(Chain(DeliveryEvent(s"Order Failed: ${errors.toList.map(_.message).mkString}"))) >>
        Option.empty[Ship].pure[F]
