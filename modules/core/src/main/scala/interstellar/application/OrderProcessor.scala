package es.eriktorr
package interstellar.application

import interstellar.domain.model.*
import interstellar.domain.services.ShippingService.ShippingError
import interstellar.domain.services.{CustomsService, ShippingService}
import interstellar.infrastructure.LogRecord
import interstellar.infrastructure.LogRecord.LogLevel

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
    T: Tell[F, Chain[LogRecord]],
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

    // Handle CustomsWarnings (from Chronicle) if they were raised as a fatal "confess"
    H.handleWith(program.map(_.some)): warnings =>
      val accumulated = warnings.toList.map(_.message).mkString(", ")
      val errorMsg = s"Order Failed due to Customs: $accumulated"
      // Log the failure as a LogRecord so SecretOps can see/redact it
      T.tell(Chain.one(LogRecord(LogLevel.ERROR, errorMsg, Map.empty)))
        >> Option.empty[Ship].pure[F]
