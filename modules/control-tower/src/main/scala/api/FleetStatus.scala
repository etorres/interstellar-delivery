package es.eriktorr
package api

import cats.derived.*
import cats.{Eq, Show}
import io.circe.Codec

final case class FleetStatus(
    status: Map[String, Int],
    limit: Option[Int],
) derives Eq,
      Show,
      Codec
