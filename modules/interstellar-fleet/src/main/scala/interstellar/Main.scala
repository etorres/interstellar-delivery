package es.eriktorr
package interstellar

import interstellar.domain.model.*
import interstellar.domain.services.ShippingService
import interstellar.domain.services.ShippingService.ShippingError
import interstellar.domain.services.ShippingService.ShippingError.{
  InsufficientFuel,
  UnreachablePlanet,
}
import interstellar.infrastructure.LogRecord
import interstellar.infrastructure.api.{InterstellarApi, TracedHttp4s}
import interstellar.infrastructure.persistence.DatabaseModule

import cats.data.Chain
import cats.effect.std.Queue
import cats.effect.{IO, IOApp, Ref}
import cats.implicits.*
import cats.mtl.*
import com.comcast.ip4s.{host, port}
import fs2.Stream
import org.http4s.ember.server.EmberServerBuilder
import org.http4s.otel4s.middleware.metrics.OtelMetrics
import org.http4s.otel4s.middleware.trace.redact.HeaderRedactor
import org.http4s.otel4s.middleware.trace.server.{ServerMiddleware, ServerSpanDataProvider}
import org.http4s.server.middleware.Metrics
import org.typelevel.log4cats.LoggerFactory
import org.typelevel.log4cats.slf4j.Slf4jFactory
import org.typelevel.otel4s.Attribute
import org.typelevel.otel4s.metrics.MeterProvider
import org.typelevel.otel4s.sdk.OpenTelemetrySdk
import org.typelevel.otel4s.sdk.exporter.otlp.autoconfigure.OtlpExportersAutoConfigure
import org.typelevel.otel4s.trace.{Tracer, TracerProvider}

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object Main extends IOApp.Simple with Context with TracedHttp4s:
  override def run: IO[Unit] =
    (
      OpenTelemetrySdk
        .autoConfigured[IO](
          _.addExportersConfigurer(OtlpExportersAutoConfigure[IO]),
        ),
      availableProcessors.flatMap(DatabaseModule.make),
    ).tupled.use: (openTelemetry, shipStore) =>
      for
        // A. Setup Shared Concurrent State
        queue <- Queue.bounded[IO, Order](10)
        logRef <- Ref[IO].of(Chain.empty[LogRecord])

        // B. Static Configuration (The Environment)
        starMap = StarMap(
          Map(
            "Jupiter" -> Planet("Jupiter", 400),
            "Mars" -> Planet("Mars", 100),
            "Saturn" -> Planet("Saturn", 800),
          ),
        )

        // C. Define MTL Instances for our Effect stack (The Bridge)
        given Ask[IO, StarMap] = Ask.const[IO, StarMap](starMap)
        given Tell[IO, Chain[LogRecord]] = logCollector(logRef)

        given MeterProvider[IO] = openTelemetry.sdk.meterProvider
        given TracerProvider[IO] = openTelemetry.sdk.tracerProvider

        given LoggerFactory[IO] = Slf4jFactory.create[IO]
        given Tracer[IO] <- TracerProvider[IO].tracer("interstellar-fleet-api").get

        logger = LoggerFactory[IO].getLogger

        // D. Worker Provisioning with Cached Persistence
        // Bridges the FS2 stream to the MTL logic
        shipWorker = (workerId: Int) =>
          Stream
            .emit(Ship(200, s"Fleet-Voyager-$workerId"))
            .covary[IO]
            .evalTap(shipStore.createShip(workerId, _))
            .evalMap(Ref[IO].of)
            .flatMap: cache =>
              // Cached Persistent State
              given Stateful[IO, Ship] =
                cachedStateful(workerId, shipStore, cache)

              // Initialize services
              val shippingService = ShippingService[IO]

              Stream
                .fromQueueUnterminated(queue)
                .evalMap: order =>
                  Tracer[IO].childOrContinue(order.traceContext):
                    Tracer[IO]
                      .span(s"worker.deliver-order")
                      .use: span =>
                        for
                          context = Map(
                            "planet" -> order.planetName,
                            "workerId" -> workerId.toString,
                          )
                          _ <- span.addAttribute(Attribute("order.planet", order.planetName))
                          _ <- logger.info(context)(s"Attempting ${order.planetName}...")
                          _ <- Handle
                            .allow[ShippingError]:
                              shippingService.deliver(order.planetName) >>
                                logger.info(context)(s"✅ Finished ${order.planetName}.")
                            .rescue:
                              case UnreachablePlanet(planetName) =>
                                logger.error(context)(s"❌ Planet $planetName not in map!")
                              case InsufficientFuel(planetName, shipId) =>
                                logger.error(context)(
                                  s"❌ $shipId has insufficient fuel for $planetName",
                                ) >> {
                                  val retryOrder = order.decrementRetries
                                  if retryOrder.hasRetries then queue.offer(retryOrder) else IO.unit
                                }
                        yield ()

        workers = Stream.range(1, 4).map(shipWorker).parJoinUnbounded

        // E. Define the HTTP Serve
        server =
          (
            OtelMetrics.serverMetricsOps[IO]().toResource,
            ServerMiddleware
              .builder[IO](
                ServerSpanDataProvider
                  .openTelemetry(uriRedactor)
                  .withRouteClassifier(routeClassifier)
                  .optIntoClientPort
                  .optIntoHttpRequestHeaders(HeaderRedactor.default)
                  .optIntoHttpResponseHeaders(HeaderRedactor.default),
              )
              .build
              .toResource,
          ).tupled.flatMap: (metricsOps, tracesOps) =>
            val businessRoutes = InterstellarApi.routes(queue, shipStore)
            val httpApp = Metrics(metricsOps)(businessRoutes).orNotFound
            EmberServerBuilder
              .default[IO]
              .withHost(host"0.0.0.0")
              .withPort(port"8080")
              .withHttpApp(tracesOps.wrapHttpApp(httpApp))
              .build

        // F. Run everything
        _ <- server.use: _ =>
          logger.info("🚀 CONTROL TOWER ONLINE at http://localhost:8080") >>
            workers.compile.drain
      yield ()
