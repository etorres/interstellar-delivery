package es.eriktorr
package interstellar.domain.models

import scala.util.control.NoStackTrace

enum ShippingError(
    val planetName: String,
    val shipId: String,
) extends RuntimeException
    with NoStackTrace:
  case UnreachablePlanet(
      override val planetName: String,
  ) extends ShippingError(planetName, "unknown")
  case InsufficientFuel(
      override val planetName: String,
      override val shipId: String,
  ) extends ShippingError(planetName, shipId)
