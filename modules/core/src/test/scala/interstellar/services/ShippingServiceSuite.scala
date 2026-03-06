package es.eriktorr
package interstellar.services

import interstellar.domain.models.*
import interstellar.services.support.ShippingServiceTestRunner
import interstellar.services.support.ShippingServiceTestRunner.{
  statefulLoggerFactory,
  TestEffect,
  TestState,
  given,
}
import interstellar.services.{CustomsService, ShippingService}

import org.typelevel.log4cats.LoggerFactory

@SuppressWarnings(Array("org.wartremover.warts.Any", "org.wartremover.warts.OptionPartial"))
final class ShippingServiceSuite extends ShippingServiceTestRunner:
  loggerFixture.test("should ship a cargo"): loggerFactory =>
    val mars = Planet("Mars", 100)
    val initialState = TestState(
      ship = Ship(fuel = 50, name = "Test Shuttle"),
      starMap = StarMap(Map("Mars" -> mars)),
    )

    given LoggerFactory[TestEffect] = loggerFactory
    val service = ShippingService[TestEffect]

    val (finalState, _) =
      service
        .deliver(mars.name)
        .run(initialState)
        .value

    assert(finalState.ship.fuel == 40, "Should have used 10 fuel")
    assert(finalState.logMessages.size == 2, "Should have recorded start and end logs")
    assert(
      finalState.logMessages.headOption.exists(_.message.contains("Initiating warp")),
      "First log should be start",
    )
    println("Unit test passed! ✅")

  test("should continue after a customs warning"):
    val initialState = TestState(
      ship = Ship(50, "Smuggler One"),
      starMap = StarMap(Map.empty),
    )
    val service = CustomsService[TestEffect]

    val (stateWithWarning, _) =
      service
        .inspectCargo("Unlicensed Space Grapes")
        .run(initialState)
        .value

    assert(stateWithWarning.customsWarnings.size == 1, "Should have one warning")
    println(s"Warning caught: ${stateWithWarning.customsWarnings.headOption.get.message}")

  test("should reject illegal cargo with fatal violation"):
    val initialState = TestState(
      ship = Ship(50, "Smuggler Two"),
      starMap = StarMap(Map.empty),
    )
    val service = CustomsService[TestEffect]

    interceptMessage[RuntimeException](
      "Fatal Customs Violation: CustomsWarning(ILLEGAL CARGO DETECTED)",
    ):
      service
        .inspectCargo("Plutonium")
        .run(initialState)

  private lazy val loggerFixture =
    FunFixture[LoggerFactory[TestEffect]](
      setup = testOptions =>
        statefulLoggerFactory(
          testName = testOptions.name,
        ),
      teardown = _ => (),
    )
