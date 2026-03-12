package es.eriktorr
package interstellar.support

import interstellar.domain.models.*
import interstellar.infrastructure.LogRecord
import interstellar.infrastructure.effects.mission.MissionStack

import cats.data.{Chain, Ior}
import cats.effect.IO

trait MissionStackFixtures:
  type ProgramResult[A] =
    IO[(Option[ShippingError], Chain[LogRecord], Ior[Chain[CustomsWarning], A])]

  final def runTest[A](
      program: MissionStack[A],
  )(onFailure: A): ProgramResult[A] =
    runTest(program).attempt.flatMap:
      case Left(error: ShippingError) => wrapError(error, onFailure)
      case Right(success) => IO.pure(success)
      case Left(other) => IO.raiseError(other)

  private def runTest[A](
      program: MissionStack[A],
  ): ProgramResult[A] =
    program.run.value.map:
      case Ior.Left(customWarnings) =>
        (Option.empty[ShippingError], Chain.empty, Ior.Left(customWarnings))
      case Ior.Right((loggedRecords, a)) =>
        (Option.empty[ShippingError], loggedRecords, Ior.Right(a))
      case Ior.Both(customWarnings, (loggedRecords, a)) =>
        (Option.empty[ShippingError], loggedRecords, Ior.Both(customWarnings, a))

  private def wrapError[A](
      shippingError: ShippingError,
      a: A,
  ): ProgramResult[A] =
    IO.pure((Option(shippingError), Chain.empty, Ior.Right(a)))
