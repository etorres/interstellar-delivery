package es.eriktorr
package domain.service

import domain.model.*
import domain.service.ShippingServiceSuite.TestInstances.{TestEffect, given}
import domain.service.ShippingServiceSuite.TestState

import cats.data.{Chain, Ior, State}
import cats.mtl.*
import cats.{Applicative, Functor, Monad}
import munit.FunSuite

@SuppressWarnings(Array("org.wartremover.warts.Any", "org.wartremover.warts.OptionPartial"))
final class ShippingServiceSuite extends FunSuite:
  test("should ship a cargo"):
    val mars = Planet("Mars", 100)
    val initialState = TestState(
      ship = Ship(fuel = 50, name = "Test Shuttle"),
      map = StarMap(Map("Mars" -> mars)),
    )

    val service = ShippingService[TestEffect]

    val (finalState, _) =
      service
        .deliver("Mars")
        .run(initialState)
        .value

    assert(finalState.ship.fuel == 40, "Should have used 10 fuel")
    assert(finalState.logs.size == 2, "Should have recorded start and end logs")
    assert(
      finalState.logs.headOption.exists(_.msg.contains("starting")),
      "First log should be start",
    )
    println("Unit test passed! ✅")

  test("should continue after a customs warning"):
    val initialState = TestState(
      ship = Ship(50, "Smuggler One"),
      map = StarMap(Map.empty),
    )

    val service = CustomsService[TestEffect]

    val (stateWithWarning, _) =
      service
        .inspectCargo("Unlicensed Space Grapes")
        .run(initialState)
        .value

    assert(stateWithWarning.warnings.size == 1)
    println(s"Warning caught: ${stateWithWarning.warnings.headOption.get.message}")

  test("should reject illegal cargo with fatal violation"):
    val initialState = TestState(
      ship = Ship(50, "Smuggler Two"),
      map = StarMap(Map.empty),
    )

    val service = CustomsService[TestEffect]

    interceptMessage[RuntimeException](
      "Fatal Customs Violation: CustomsWarning(ILLEGAL CARGO DETECTED)",
    ):
      service
        .inspectCargo("Plutonium")
        .run(initialState)
        .value

@SuppressWarnings(Array("org.wartremover.warts.Any", "org.wartremover.warts.Throw"))
object ShippingServiceSuite:
  final case class TestState(
      ship: Ship,
      map: StarMap,
      logs: Chain[DeliveryEvent] = Chain.empty,
      warnings: Chain[CustomsWarning] = Chain.empty,
  )

  object TestInstances:
    type TestEffect[A] = State[TestState, A]

    given Ask[TestEffect, StarMap] =
      new Ask[TestEffect, StarMap]:
        override def applicative: Applicative[TestEffect] =
          cats.Applicative[TestEffect]

        override def ask[E2 >: StarMap]: TestEffect[E2] =
          State.inspect(_.map)

    given Stateful[TestEffect, Ship] =
      new Stateful[TestEffect, Ship]:
        override def monad: Monad[TestEffect] =
          cats.Monad[TestEffect]

        override def get: TestEffect[Ship] =
          State.inspect(_.ship)

        override def set(ship: Ship): TestEffect[Unit] =
          State.modify(_.copy(ship = ship))

    given Tell[TestEffect, Chain[DeliveryEvent]] =
      new Tell[TestEffect, Chain[DeliveryEvent]]:
        override def functor: Functor[TestEffect] =
          cats.Applicative[TestEffect]

        override def tell(
            chain: Chain[DeliveryEvent],
        ): TestEffect[Unit] =
          State.modify: currentState =>
            currentState.copy(logs = currentState.logs ++ chain)

    given Chronicle[TestEffect, Chain[CustomsWarning]] =
      new Chronicle[TestEffect, Chain[CustomsWarning]]:
        override def monad: Monad[TestEffect] =
          cats.Monad[TestEffect]

        override def dictate(
            chain: Chain[CustomsWarning],
        ): TestEffect[Unit] =
          State.modify: currentState =>
            currentState.copy(warnings = currentState.warnings ++ chain)

        override def confess[A](
            chain: Chain[CustomsWarning],
        ): TestEffect[A] =
          throw RuntimeException(s"Fatal Customs Violation: ${chain.toList.mkString(", ")}")

        override def materialize[A](
            fa: TestEffect[A],
        ): TestEffect[Ior[Chain[CustomsWarning], A]] =
          State: currentState =>
            val (newState, value) = fa.run(currentState).value
            val warnings = newState.warnings
            val ior =
              if warnings.isEmpty then Ior.right(value)
              else Ior.both(warnings, value)
            (newState.copy(warnings = Chain.empty), ior)

    given Raise[TestEffect, String] =
      new Raise[TestEffect, String]:
        override def functor: Functor[TestEffect] =
          cats.Applicative[TestEffect]

        override def raise[E <: String, A](error: E): TestEffect[A] =
          throw RuntimeException(s"Error raised: $error")
