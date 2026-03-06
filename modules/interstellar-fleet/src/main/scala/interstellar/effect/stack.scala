package es.eriktorr
package interstellar.effect

import interstellar.domain.model.CustomsWarning
import interstellar.domain.services.ShippingService.ShippingError
import interstellar.infrastructure.LogRecord

import cats.data.{Chain, IorT, WriterT}
import cats.effect.IO
import cats.mtl.Raise
import cats.{~>, Functor}
import org.typelevel.otel4s.KindTransformer
import org.typelevel.otel4s.trace.Tracer

type MissionStack[A] = WriterT[IorT[IO, Chain[CustomsWarning], *], Chain[LogRecord], A]

object stack:
  private given KindTransformer[IO, MissionStack] =
    new KindTransformer[IO, MissionStack]:
      override val liftK: IO ~> MissionStack =
        new (IO ~> MissionStack):
          override def apply[A](fa: IO[A]): MissionStack[A] =
            WriterT.liftF(IorT.liftF(fa))

      override def limitedMapK[A](
          ga: MissionStack[A],
      )(f: IO ~> IO): MissionStack[A] =
        ga.mapK(
          new (IorT[IO, Chain[CustomsWarning], *] ~> IorT[IO, Chain[CustomsWarning], *]):
            override def apply[B](
                iorB: IorT[IO, Chain[CustomsWarning], B],
            ): IorT[IO, Chain[CustomsWarning], B] =
              iorB.mapK(f),
        )

  given missionStackTracer(using T: Tracer[IO]): Tracer[MissionStack] =
    T.liftTo[MissionStack]

  given missionStackRaise(using
      R: Raise[IO, ShippingError],
  ): Raise[MissionStack, ShippingError] =
    new Raise[MissionStack, ShippingError]:
      override def functor: Functor[MissionStack] =
        summon[Functor[MissionStack]]

      override def raise[E2 <: ShippingError, A](e: E2): MissionStack[A] =
        WriterT.liftF(IorT.liftF(R.raise(e)))
