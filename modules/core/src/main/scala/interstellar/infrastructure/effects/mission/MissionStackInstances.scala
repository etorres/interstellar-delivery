package es.eriktorr
package interstellar.infrastructure.effects.mission

import interstellar.domain.models.ShippingError
import interstellar.infrastructure.effects.mission.MissionStackBridge.given

import cats.Functor
import cats.data.{IorT, WriterT}
import cats.effect.IO
import cats.mtl.Raise
import org.typelevel.otel4s.trace.Tracer

object MissionStackInstances:
  given missionStackTracer(using
      tracer: Tracer[IO],
  ): Tracer[MissionStack] =
    tracer.liftTo[MissionStack]

  given missionStackRaise(using
      R: Raise[IO, ShippingError],
  ): Raise[MissionStack, ShippingError] =
    new Raise[MissionStack, ShippingError]:
      override def functor: Functor[MissionStack] =
        summon[Functor[MissionStack]]

      override def raise[E2 <: ShippingError, A](e: E2): MissionStack[A] =
        WriterT.liftF(IorT.liftF(R.raise(e)))
