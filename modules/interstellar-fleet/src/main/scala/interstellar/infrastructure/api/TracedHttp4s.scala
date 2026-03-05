package es.eriktorr
package interstellar.infrastructure.api

import cats.effect.IO
import cats.implicits.*
import org.http4s.Uri.Fragment
import org.http4s.dsl.Http4sDsl
import org.http4s.otel4s.middleware.server.RouteClassifier
import org.http4s.otel4s.middleware.trace.client.UriRedactor
import org.http4s.otel4s.middleware.trace.redact
import org.http4s.{Query, Uri}

trait TracedHttp4s:
  final def uriRedactor: UriRedactor =
    new UriRedactor:
      override def redactPath(path: Uri.Path): Uri.Path =
        if path.isEmpty then path
        else Uri.Path.Root / redact.REDACTED

      override def redactQuery(query: Query): Query =
        if query.isEmpty then query
        else Query(redact.REDACTED -> None)

      override def redactFragment(fragment: Fragment): Option[Fragment] =
        (if fragment.isEmpty then fragment else redact.REDACTED).some

  final def routeClassifier: RouteClassifier =
    val http4sDsl = Http4sDsl[IO]
    import http4sDsl.*

    RouteClassifier.of[IO] {
      case POST -> Root / "order" =>
        "/order"
      case GET -> Root / "fleet" =>
        "/fleet"
    }
