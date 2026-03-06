package es.eriktorr
package interstellar.domain.models

import scala.util.control.NoStackTrace

enum ShippingError(
    val planetName: String,
) extends RuntimeException
    with NoStackTrace:
  case UnreachablePlanet(
      override val planetName: String,
  ) extends ShippingError(planetName)
  case InsufficientFuel(
      override val planetName: String,
      shipId: String,
  ) extends ShippingError(planetName)
  case CustomsRejection(
      override val planetName: String,
      cargo: String,
  ) extends ShippingError(planetName)
