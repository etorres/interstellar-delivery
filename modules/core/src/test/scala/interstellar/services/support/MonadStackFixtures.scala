package es.eriktorr
package interstellar.services.support

import interstellar.domain.models.*
import interstellar.infrastructure.LogRecord

import cats.data.*
import cats.{~>, Eval, MonadError, MonadThrow}
import org.typelevel.otel4s.trace.Tracer

@SuppressWarnings(Array("org.wartremover.warts.Any", "org.wartremover.warts.AsInstanceOf"))
object MonadStackFixtures:
  type FatalErrorStack[A] = EitherT[Eval, ShippingError, A]
  type WarningStack[A] = IorT[FatalErrorStack, Chain[CustomsWarning], A]
  type EventStack[A] = WriterT[WarningStack, Chain[LogRecord], A]
  type ShipStack[A] = StateT[EventStack, Ship, A]
  type EffectStack[A] = ReaderT[ShipStack, StarMap, A]

  given Tracer[EffectStack] = Tracer.noop[EffectStack]

  given MonadThrow[FatalErrorStack] =
    summon[MonadError[FatalErrorStack, ShippingError]]
      .asInstanceOf[MonadThrow[FatalErrorStack]]

  given MonadThrow[EffectStack] =
    summon[MonadThrow[EffectStack]]

  val evalToStack: Eval ~> EffectStack =
    new (Eval ~> EffectStack):
      override def apply[A](fa: Eval[A]): EffectStack[A] =
        ReaderT.liftF(StateT.liftF(WriterT.liftF(IorT.liftF(EitherT.liftF(fa)))))
