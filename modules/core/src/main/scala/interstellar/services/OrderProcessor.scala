package es.eriktorr
package interstellar.services

import interstellar.domain.models.*

import cats.Monad
import cats.data.Chain
import cats.implicits.*
import cats.mtl.{Handle, Raise, Stateful}
import org.typelevel.log4cats.LoggerFactory

@SuppressWarnings(Array("org.wartremover.warts.Any"))
final class OrderProcessor[F[_]: {LoggerFactory, Monad}](
    shipping: ShippingService[F],
    customs: CustomsService[F],
)(using
    S: Stateful[F, Ship],
    H: Handle[F, Chain[CustomsWarning]],
):
  private val logger = LoggerFactory[F].getLogger

  def processOrder(
      planetName: String,
      cargo: String,
  )(using R: Raise[F, ShippingError]): F[Option[Ship]] =
    val program =
      for
        _ <- customs.inspectCargo(cargo)
        _ <- shipping.deliver(planetName)
        finalShip <- S.get
      yield finalShip

    // Handle CustomsWarnings (from Chronicle) if they were raised as a fatal "confess"
    H.handleWith(program.map(_.some)): warnings =>
      val accumulated = warnings.toList.map(_.message).mkString(", ")
      val errorMsg = s"Order Failed due to Customs: $accumulated"
      for
        _ <- logger.error(Map("target" -> planetName))(errorMsg)
        _ <- R.raise[ShippingError, Unit](
          ShippingError.CustomsRejection(planetName, cargo),
        )
      yield Option.empty[Ship]
