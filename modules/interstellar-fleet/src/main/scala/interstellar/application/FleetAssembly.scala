package es.eriktorr
package interstellar.application

import interstellar.domain.models.*
import interstellar.infrastructure.{DualStreamFactory, LogRecord}
import interstellar.infrastructure.effects.mission.MissionStack
import interstellar.infrastructure.effects.mission.MissionStackBridge.ioToMissionStack
import interstellar.infrastructure.effects.mission.MissionStackInstances.given
import interstellar.security.SecretOps
import interstellar.services.{CustomsService, OrderProcessor, ShippingService}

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
    given LoggerFactory[MissionStack] =
      DualStreamFactory.create[MissionStack](L.mapK(ioToMissionStack))

    val shipping = ShippingService[MissionStack]
    val customs = CustomsService[MissionStack]

    val processor = OrderProcessor[MissionStack](shipping, customs)
    val secretOps = SecretOps[MissionStack](processor)

    val missionAction =
      secretOps.executeSecretMission(
        order.planetName,
        order.cargo,
        map,
      )

    missionAction.run.value.flatMap:
      case Ior.Left(failures) => reportFailure(failures)
      case Ior.Right((redactedLogs, _)) => saveToAuditTrail(redactedLogs)
      case Ior.Both(warnings, (redactedLogs, _)) =>
        reportWarnings(warnings) >> saveToAuditTrail(redactedLogs)

  private def saveToAuditTrail(
      logs: Chain[LogRecord],
  )(using L: LoggerFactory[IO]) =
    L.fromName("audit-trail")
      .flatMap: auditLogger =>
        logs
          .traverse: logRecord =>
            auditLogger.info(logRecord.context)(s"🕵 ${logRecord.message}")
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
