package es.eriktorr

import domain.model.*
import domain.service.ShippingService

import cats.data.{Chain, EitherT, ReaderT, StateT, WriterT}
import cats.implicits.*

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object ShippingServiceApp:
  // Our Monad Stack: Reader (Map) -> State (Ship) -> Writer (Logs) -> Option (for simplicity)
  // Building from the inside out:
  // 1. WriterT wraps Option and logs DeliveryEvents
  private type WriterType[A] = WriterT[Option, Chain[DeliveryEvent], A]

  // 2. StateT wraps WriterType and manages Ship state
  private type StateType[A] = StateT[WriterType, Ship, A]

  // 3. ReaderT wraps StateType and provides StarMap environment
  private type ReaderType[A] = ReaderT[StateType, StarMap, A]

  // 4. EitherT wraps ReaderType and provides Raise
  private type EffectStack[A] = EitherT[ReaderType, String, A]

  def run(): Unit =
    val service = ShippingService[EffectStack]

    val initialMap = StarMap(Map("Mars" -> Planet("Mars", 100)))
    val initialShip = Ship(fuel = 50, name = "The Millennium Scalpel")

    val result =
      service
        .deliver("Mars")
        .value
        .run(initialMap)
        .run(initialShip)
        .run

    result match
      case Some((events, (finalShip, _))) =>
        println("--- LOGS ---")
        events.toList.foreach(e => println(e.msg))
        println(s"--- FINAL SHIP STATE ---")
        println(finalShip)
      case None =>
        println("Something went wrong!")
