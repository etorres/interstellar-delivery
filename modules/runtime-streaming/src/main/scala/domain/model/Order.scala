package es.eriktorr
package domain.model

import cats.derived.*
import cats.{Eq, Show}
import io.circe.Codec

final case class Order(
    planetName: String,
    cargo: String,
) derives Eq,
      Show,
      Codec
