package es.eriktorr
package interstellar.domain.services.support

import interstellar.domain.model.*

import cats.data.{Chain, Ior, State}
import cats.implicits.*
import cats.mtl.{Ask, Chronicle, Raise, Stateful}
import cats.{Applicative, Functor, Monad}
import es.eriktorr.interstellar.domain.services.ShippingService.ShippingError
import munit.FunSuite
import org.typelevel.log4cats.testing.StructuredTestingLogger
import org.typelevel.log4cats.testing.StructuredTestingLogger.*
import org.typelevel.log4cats.{LoggerFactory, SelfAwareStructuredLogger}
import org.typelevel.otel4s.trace.Tracer

abstract class ShippingServiceTestRunner extends FunSuite

@SuppressWarnings(Array("org.wartremover.warts.Any", "org.wartremover.warts.Throw"))
object ShippingServiceTestRunner:
  final case class TestState(
      ship: Ship,
      starMap: StarMap,
      customsWarnings: Chain[CustomsWarning] = Chain.empty,
      logMessages: Chain[LogMessage] = Chain.empty,
  )

  type TestEffect[A] = State[TestState, A]

  given Tracer[TestEffect] = Tracer.noop[TestEffect]

  given Ask[TestEffect, StarMap] =
    new Ask[TestEffect, StarMap]:
      override def applicative: Applicative[TestEffect] =
        summon[Applicative[TestEffect]]

      override def ask[E2 >: StarMap]: TestEffect[E2] =
        State.inspect(_.starMap)

  given Stateful[TestEffect, Ship] =
    new Stateful[TestEffect, Ship]:
      override def monad: Monad[TestEffect] =
        summon[Monad[TestEffect]]

      override def get: TestEffect[Ship] =
        State.inspect(_.ship)

      override def set(ship: Ship): TestEffect[Unit] =
        State.modify(_.copy(ship = ship))

  given Chronicle[TestEffect, Chain[CustomsWarning]] =
    new Chronicle[TestEffect, Chain[CustomsWarning]]:
      override def monad: Monad[TestEffect] =
        summon[Monad[TestEffect]]

      override def dictate(
          chain: Chain[CustomsWarning],
      ): TestEffect[Unit] =
        State.modify: currentState =>
          currentState.copy(
            customsWarnings = currentState.customsWarnings ++ chain,
          )

      override def confess[A](
          chain: Chain[CustomsWarning],
      ): TestEffect[A] =
        throw RuntimeException(s"Fatal Customs Violation: ${chain.toList.mkString(", ")}")

      override def materialize[A](
          fa: TestEffect[A],
      ): TestEffect[Ior[Chain[CustomsWarning], A]] =
        State: currentState =>
          val (newState, value) = fa.run(currentState).value
          val warnings = newState.customsWarnings
          val ior =
            if warnings.isEmpty then Ior.right(value)
            else Ior.both(warnings, value)
          (newState.copy(customsWarnings = Chain.empty), ior)

  given Raise[TestEffect, ShippingError] =
    new Raise[TestEffect, ShippingError]:
      override def functor: Functor[TestEffect] =
        summon[Applicative[TestEffect]]

      override def raise[E <: ShippingError, A](error: E): TestEffect[A] =
        throw RuntimeException(s"Error raised", error)

  def statefulLoggerFactory(
      testName: String,
      traceEnabled: Boolean = true,
      debugEnabled: Boolean = true,
      infoEnabled: Boolean = true,
      warnEnabled: Boolean = true,
      errorEnabled: Boolean = true,
  ): LoggerFactory[TestEffect] =
    new LoggerFactory[TestEffect]:
      private val monad = summon[Monad[TestEffect]]

      private val noop = monad.unit

      private val logger =
        new StructuredTestingLogger[TestEffect]:
          private def appendLogMessage(
              logeMessage: LogMessage,
          ): TestEffect[Unit] =
            State.modify: currentState =>
              currentState.copy(
                logMessages = currentState.logMessages.append(logeMessage),
              )

          override def logged: TestEffect[Vector[LogMessage]] =
            State.inspect(_.logMessages.toVector)

          override def isTraceEnabled: TestEffect[Boolean] = monad.pure(traceEnabled)

          override def isDebugEnabled: TestEffect[Boolean] = monad.pure(debugEnabled)

          override def isInfoEnabled: TestEffect[Boolean] = monad.pure(infoEnabled)

          override def isWarnEnabled: TestEffect[Boolean] = monad.pure(warnEnabled)

          override def isErrorEnabled: TestEffect[Boolean] = monad.pure(errorEnabled)

          override def error(message: => String): TestEffect[Unit] =
            if errorEnabled then appendLogMessage(ERROR(message, None)) else noop

          override def error(t: Throwable)(message: => String): TestEffect[Unit] =
            if errorEnabled then appendLogMessage(ERROR(message, t.some)) else noop

          override def error(ctx: Map[String, String])(message: => String): TestEffect[Unit] =
            if errorEnabled then appendLogMessage(ERROR(message, None, ctx)) else noop

          override def error(
              ctx: Map[String, String],
              t: Throwable,
          )(message: => String): TestEffect[Unit] =
            if errorEnabled then appendLogMessage(ERROR(message, t.some, ctx)) else noop

          override def warn(message: => String): TestEffect[Unit] =
            if warnEnabled then appendLogMessage(WARN(message, None)) else noop

          override def warn(t: Throwable)(message: => String): TestEffect[Unit] =
            if warnEnabled then appendLogMessage(WARN(message, t.some)) else noop

          override def warn(ctx: Map[String, String])(message: => String): TestEffect[Unit] =
            if warnEnabled then appendLogMessage(WARN(message, None, ctx)) else noop

          override def warn(
              ctx: Map[String, String],
              t: Throwable,
          )(message: => String): TestEffect[Unit] =
            if warnEnabled then appendLogMessage(WARN(message, t.some, ctx)) else noop

          override def info(message: => String): TestEffect[Unit] =
            if infoEnabled then appendLogMessage(INFO(message, None)) else noop

          override def info(t: Throwable)(message: => String): TestEffect[Unit] =
            if infoEnabled then appendLogMessage(INFO(message, t.some)) else noop

          override def info(ctx: Map[String, String])(message: => String): TestEffect[Unit] =
            if infoEnabled then appendLogMessage(INFO(message, None, ctx)) else noop

          override def info(
              ctx: Map[String, String],
              t: Throwable,
          )(message: => String): TestEffect[Unit] =
            if infoEnabled then appendLogMessage(INFO(message, t.some, ctx)) else noop

          override def debug(message: => String): TestEffect[Unit] =
            if debugEnabled then appendLogMessage(DEBUG(message, None)) else noop

          override def debug(t: Throwable)(message: => String): TestEffect[Unit] =
            if debugEnabled then appendLogMessage(DEBUG(message, t.some)) else noop

          override def debug(ctx: Map[String, String])(message: => String): TestEffect[Unit] =
            if debugEnabled then appendLogMessage(DEBUG(message, None, ctx)) else noop

          override def debug(
              ctx: Map[String, String],
              t: Throwable,
          )(message: => String): TestEffect[Unit] =
            if debugEnabled then appendLogMessage(DEBUG(message, t.some, ctx)) else noop

          override def trace(message: => String): TestEffect[Unit] =
            if traceEnabled then appendLogMessage(TRACE(message, None)) else noop

          override def trace(t: Throwable)(message: => String): TestEffect[Unit] =
            if traceEnabled then appendLogMessage(TRACE(message, t.some)) else noop

          override def trace(ctx: Map[String, String])(message: => String): TestEffect[Unit] =
            if traceEnabled then appendLogMessage(TRACE(message, None, ctx)) else noop

          override def trace(
              ctx: Map[String, String],
              t: Throwable,
          )(message: => String): TestEffect[Unit] =
            if traceEnabled then appendLogMessage(TRACE(message, t.some, ctx)) else noop
        end new

      override def getLoggerFromName(
          name: String,
      ): SelfAwareStructuredLogger[TestEffect] =
        logger.addContext(Map("TestName" -> testName))

      override def fromName(
          name: String,
      ): TestEffect[SelfAwareStructuredLogger[TestEffect]] =
        monad.pure(getLoggerFromName(name))
    end new
