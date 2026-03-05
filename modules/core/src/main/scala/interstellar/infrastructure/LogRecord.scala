package es.eriktorr
package interstellar.infrastructure

final case class LogRecord(
    level: LogRecord.LogLevel,
    message: String,
    context: Map[String, String],
    cause: Option[Throwable] = Option.empty[Throwable],
)

object LogRecord:
  enum LogLevel:
    case TRACE, DEBUG, INFO, WARN, ERROR
