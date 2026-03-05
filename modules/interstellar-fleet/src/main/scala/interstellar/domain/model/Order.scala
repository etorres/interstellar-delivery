package es.eriktorr
package interstellar.domain.model

import cats.derived.*
import cats.{Eq, Show}
import io.circe.Codec

final case class Order(
    planetName: String,
    cargo: String,
    retries: Int,
) derives Eq,
      Show,
      Codec:
  def decrementRetries: Order =
    copy(retries = retries - 1)

  def hasRetries: Boolean = retries > 0
