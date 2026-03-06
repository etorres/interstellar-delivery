package es.eriktorr
package interstellar.infrastructure

import cats.Monad
import cats.data.Chain
import cats.implicits.*
import cats.mtl.Tell
import org.typelevel.log4cats.{LoggerFactory, SelfAwareStructuredLogger}

object DualStreamFactory:
  def create[F[_]: Monad](
      realFactory: LoggerFactory[F],
  )(using T: Tell[F, Chain[LogRecord]]): LoggerFactory[F] =
    new LoggerFactory[F]:
      private def wrap(
          realLogger: SelfAwareStructuredLogger[F],
      ): SelfAwareStructuredLogger[F] =
        new SelfAwareStructuredLogger[F]:
          private val emptyCtx = Map.empty[String, String]
          private val yes = true.pure[F]

          private def log(
              level: LogRecord.LogLevel,
              ctx: Map[String, String],
              msg: String,
              err: Option[Throwable],
          ): F[Unit] =
            T.tell(Chain.one(LogRecord(level, msg, ctx, err)))

          private def capture(
              level: LogRecord.LogLevel,
              ctx: Map[String, String],
              err: Option[Throwable],
              msg: => String,
          )(emit: String => F[Unit]): F[Unit] =
            val rendered = msg
            emit(rendered) >> log(level, ctx, rendered, err)

          private def capture(
              level: LogRecord.LogLevel,
              ctx: Map[String, String],
              msg: => String,
          )(emit: String => F[Unit]): F[Unit] =
            capture(level, ctx, none[Throwable], msg)(emit)

          override def isTraceEnabled: F[Boolean] = yes
          override def isDebugEnabled: F[Boolean] = yes
          override def isInfoEnabled: F[Boolean] = yes
          override def isWarnEnabled: F[Boolean] = yes
          override def isErrorEnabled: F[Boolean] = yes

          override def trace(ctx: Map[String, String])(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.TRACE, ctx, msg)(m => realLogger.trace(ctx)(m))
          override def trace(ctx: Map[String, String], t: Throwable)(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.TRACE, ctx, t.some, msg)(m => realLogger.trace(ctx, t)(m))
          override def trace(t: Throwable)(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.TRACE, emptyCtx, t.some, msg)(m => realLogger.trace(t)(m))
          override def trace(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.TRACE, emptyCtx, msg)(m => realLogger.trace(m))

          override def debug(ctx: Map[String, String])(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.DEBUG, ctx, msg)(m => realLogger.debug(ctx)(m))
          override def debug(ctx: Map[String, String], t: Throwable)(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.DEBUG, ctx, t.some, msg)(m => realLogger.debug(ctx, t)(m))
          override def debug(t: Throwable)(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.DEBUG, emptyCtx, t.some, msg)(m => realLogger.debug(t)(m))
          override def debug(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.DEBUG, emptyCtx, msg)(m => realLogger.debug(m))

          override def info(ctx: Map[String, String])(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.INFO, ctx, msg)(m => realLogger.info(ctx)(m))
          override def info(ctx: Map[String, String], t: Throwable)(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.INFO, ctx, t.some, msg)(m => realLogger.info(ctx, t)(m))
          override def info(t: Throwable)(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.INFO, emptyCtx, t.some, msg)(m => realLogger.info(t)(m))
          override def info(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.INFO, emptyCtx, msg)(m => realLogger.info(m))

          override def warn(ctx: Map[String, String])(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.WARN, ctx, msg)(m => realLogger.warn(ctx)(m))
          override def warn(ctx: Map[String, String], t: Throwable)(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.WARN, ctx, t.some, msg)(m => realLogger.warn(ctx, t)(m))
          override def warn(t: Throwable)(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.WARN, emptyCtx, t.some, msg)(m => realLogger.warn(t)(m))
          override def warn(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.WARN, emptyCtx, msg)(m => realLogger.warn(m))

          override def error(ctx: Map[String, String])(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.ERROR, ctx, msg)(m => realLogger.error(ctx)(m))
          override def error(ctx: Map[String, String], t: Throwable)(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.ERROR, ctx, t.some, msg)(m => realLogger.error(ctx, t)(m))
          override def error(t: Throwable)(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.ERROR, emptyCtx, t.some, msg)(m => realLogger.error(t)(m))
          override def error(msg: => String): F[Unit] =
            capture(LogRecord.LogLevel.ERROR, emptyCtx, msg)(m => realLogger.error(m))

      override def getLoggerFromName(
          name: String,
      ): SelfAwareStructuredLogger[F] =
        wrap(realFactory.getLoggerFromName(name))

      override def fromName(
          name: String,
      ): F[SelfAwareStructuredLogger[F]] =
        realFactory.fromName(name).map(wrap)
