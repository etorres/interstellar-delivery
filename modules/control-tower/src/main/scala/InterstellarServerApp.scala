package es.eriktorr

import api.InterstellarApi

import cats.effect.{IO, IOApp}
import com.comcast.ip4s.{host, port}
import org.http4s.ember.server.EmberServerBuilder

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object InterstellarServerApp extends IOApp.Simple with InterstellarContext:
  override def run: IO[Unit] =
    createContext(3).flatMap:
      case (logRef, queue, registry, workers) =>
        EmberServerBuilder
          .default[IO]
          .withHost(host"0.0.0.0")
          .withPort(port"8080")
          .withHttpApp(InterstellarApi.routes(queue, registry).orNotFound)
          .build
          .use: _ =>
            for
              _ <- IO.println("🚀 CONTROL TOWER ONLINE at http://localhost:8080")
              _ <- workers.compile.drain
            yield ()
