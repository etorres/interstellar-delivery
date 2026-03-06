package es.eriktorr
package interstellar.domain.models

import cats.derived.*
import cats.{Eq, Show}
import io.circe.{Codec, Decoder, Encoder}
import org.typelevel.otel4s.trace.SpanContext

final case class Order(
    planetName: String,
    cargo: String,
    retries: Int,
    traceContext: Option[SpanContext],
) derives Eq,
      Show:
  def decrementRetries: Order =
    copy(retries = retries - 1)

  def hasRetries: Boolean = retries > 0

object Order:
  given Codec[Order] =
    Codec.from(
      Decoder.forProduct2[Order, String, String]("planetName", "cargo"): (planetName, cargo) =>
        Order(planetName, cargo, 3, Option.empty[SpanContext]),
      Encoder.forProduct2[Order, String, String]("planetName", "cargo"): order =>
        (order.planetName, order.cargo),
    )
