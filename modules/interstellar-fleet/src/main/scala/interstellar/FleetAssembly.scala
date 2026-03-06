package es.eriktorr
package interstellar

import interstellar.application.{OrderProcessor, SecretOps}
import interstellar.domain.model.*
import interstellar.domain.services.ShippingService.ShippingError
import interstellar.domain.services.{CustomsService, ShippingService}
import interstellar.effect.MissionStack
import interstellar.effect.stack.given
import interstellar.infrastructure.{InterceptableFactory, LogRecord}

import cats.data.{Chain, Ior, IorT, WriterT}
import cats.effect.IO
import cats.implicits.*
import cats.mtl.{Handle, Local, Raise, Stateful}
import org.typelevel.log4cats.LoggerFactory
import org.typelevel.otel4s.trace.Tracer

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object FleetAssembly:
  def runSecretMission(
      map: StarMap,
      order: Order,
  )(using
      A: Local[IO, StarMap],
      S: Stateful[IO, Ship],
      T: Tracer[IO],
      L: LoggerFactory[IO],
      R: Raise[IO, ShippingError],
  ): IO[Unit] =
    given LoggerFactory[MissionStack] = InterceptableFactory.create[MissionStack]

    val shipping = ShippingService[MissionStack]
    val customs = CustomsService[MissionStack]

    val processor = OrderProcessor[MissionStack](shipping, customs)
    val secretOps = SecretOps[MissionStack](processor)

    val missionAction = secretOps.executeSecretMission(order.planetName, order.cargo, map)

    missionAction.run.value.flatMap:
      case Ior.Left(failures) => reportFailure(failures)
      case Ior.Right((logs, _)) => flushLogs(logs)
      case Ior.Both(warnings, (logs, _)) =>
        reportWarnings(warnings) >> flushLogs(logs)

  private def flushLogs(
      logs: Chain[LogRecord],
  )(using L: LoggerFactory[IO]) =
    val logger = L.getLogger
    logs
      .traverse: logRecord =>
        logger.info(logRecord.context)(logRecord.message)
      .void

  private def reportWarnings(
      warnings: Chain[CustomsWarning],
  )(using L: LoggerFactory[IO]) =
    val logger = L.getLogger
    warnings
      .traverse: warning =>
        logger.warn(s"⚠️ Customs: ${warning.message}")
      .void

  private def reportFailure(
      failures: Chain[CustomsWarning],
  )(using L: LoggerFactory[IO]) =
    L.getLogger.error(s"🔴 Mission Aborted: ${failures.toList.map(_.message).mkString(", ")}")
