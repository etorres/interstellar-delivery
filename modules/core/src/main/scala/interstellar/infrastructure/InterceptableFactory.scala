package es.eriktorr
package interstellar.infrastructure

import cats.Applicative
import cats.data.Chain
import cats.implicits.*
import cats.mtl.Tell
import org.typelevel.log4cats.{LoggerFactory, SelfAwareStructuredLogger}

object InterceptableFactory:
  def create[F[_]: Applicative](using
      T: Tell[F, Chain[LogRecord]],
  ): LoggerFactory[F] =
    new LoggerFactory[F]:
      override def getLoggerFromName(
          name: String,
      ): SelfAwareStructuredLogger[F] =
        new SelfAwareStructuredLogger[F]:
          private def log(
              level: LogRecord.LogLevel,
              ctx: Map[String, String],
              msg: String,
              err: Option[Throwable] = none[Throwable],
          ): F[Unit] =
            T.tell(Chain.one(LogRecord(level, msg, ctx, err)))

          private val yes = true.pure[F]

          override def isTraceEnabled: F[Boolean] = yes
          override def isDebugEnabled: F[Boolean] = yes
          override def isInfoEnabled: F[Boolean] = yes
          override def isWarnEnabled: F[Boolean] = yes
          override def isErrorEnabled: F[Boolean] = yes

          override def trace(ctx: Map[String, String])(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.TRACE, ctx, msg)
          override def trace(ctx: Map[String, String], t: Throwable)(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.TRACE, ctx, msg, t.some)
          override def trace(t: Throwable)(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.TRACE, Map.empty, msg, t.some)
          override def trace(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.TRACE, Map.empty, msg)

          override def debug(ctx: Map[String, String])(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.DEBUG, ctx, msg)
          override def debug(ctx: Map[String, String], t: Throwable)(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.DEBUG, ctx, msg, t.some)
          override def debug(t: Throwable)(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.DEBUG, Map.empty, msg, t.some)
          override def debug(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.DEBUG, Map.empty, msg)

          override def info(ctx: Map[String, String])(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.INFO, ctx, msg)
          override def info(ctx: Map[String, String], t: Throwable)(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.INFO, ctx, msg, t.some)
          override def info(t: Throwable)(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.INFO, Map.empty, msg, t.some)
          override def info(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.INFO, Map.empty, msg)

          override def warn(ctx: Map[String, String])(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.WARN, ctx, msg)
          override def warn(ctx: Map[String, String], t: Throwable)(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.WARN, ctx, msg, t.some)
          override def warn(t: Throwable)(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.WARN, Map.empty, msg, t.some)
          override def warn(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.WARN, Map.empty, msg)

          override def error(ctx: Map[String, String])(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.ERROR, ctx, msg)
          override def error(ctx: Map[String, String], t: Throwable)(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.ERROR, ctx, msg, t.some)
          override def error(t: Throwable)(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.ERROR, Map.empty, msg, t.some)
          override def error(msg: => String): F[Unit] =
            log(LogRecord.LogLevel.ERROR, Map.empty, msg)

      override def fromName(
          name: String,
      ): F[SelfAwareStructuredLogger[F]] =
        getLoggerFromName(name).pure[F]
