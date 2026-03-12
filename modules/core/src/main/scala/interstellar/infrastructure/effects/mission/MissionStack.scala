package es.eriktorr
package interstellar.infrastructure.effects.mission

import interstellar.domain.models.CustomsWarning
import interstellar.infrastructure.LogRecord

import cats.data.{Chain, IorT, WriterT}
import cats.effect.IO

type MissionStack[A] = WriterT[IorT[IO, Chain[CustomsWarning], *], Chain[LogRecord], A]
