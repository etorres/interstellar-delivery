package es.eriktorr
package interstellar.infrastructure.effects.mission

import interstellar.domain.models.CustomsWarning

import cats.data.{Chain, IorT, WriterT}
import cats.effect.IO
import cats.~>
import org.typelevel.otel4s.KindTransformer

object MissionStackBridge:
  val ioToMissionStack: IO ~> MissionStack =
    new (IO ~> MissionStack):
      override def apply[A](fa: IO[A]): MissionStack[A] =
        WriterT.liftF(IorT.liftF(fa))

  given KindTransformer[IO, MissionStack] =
    new KindTransformer[IO, MissionStack]:
      override val liftK: IO ~> MissionStack = ioToMissionStack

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

  given IO ~> MissionStack = ioToMissionStack
