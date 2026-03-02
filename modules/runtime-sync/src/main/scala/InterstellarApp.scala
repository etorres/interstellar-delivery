package es.eriktorr

import application.{OrderProcessor, SecretOps}
import domain.model.*
import domain.service.{CustomsService, ShippingService}

import cats.Id
import cats.data.*

@SuppressWarnings(Array("org.wartremover.warts.Any"))
object InterstellarApp:
  // The Stack:
  // 1. EitherT (Error/Chronicle handling)
  // 2. ReaderT (StarMap / Ask / Local)
  // 3. StateT (Ship / Stateful)
  // 4. IorT (Logs / Tell / Listen)
  private type Base[A] = WriterT[Id, Chain[DeliveryEvent], A]
  private type Stated[A] = StateT[Base, Ship, A]
  private type Read[A] = ReaderT[Stated, StarMap, A]
  private type Monitored[A] = IorT[Read, Chain[CustomsWarning], A]
  private type Effect[A] = EitherT[Monitored, String, A]

  def run(): Unit =
    // 1. Instantiate the Services
    // Because of cats-mtl, these services don't care about the stack above!
    val customs = CustomsService[Effect]
    val shipping = ShippingService[Effect]
    val processor = OrderProcessor[Effect](shipping, customs)
    val secretOps = SecretOps[Effect](processor)

    // 2. Setup initial data
    val publicMap = StarMap(Map("Mars" -> Planet("Mars", 100)))
    val secretMap = StarMap(Map("Base-X" -> Planet("Base-X", 500)))
    val myShip = Ship(fuel = 1000, name = "The Ghost")

    // 3. Run the Program
    // We peel back the layers in reverse order of the stack
    val program = secretOps.executeSecretMission("Base-X", "Unlicensed Space Grapes", secretMap)

    val result =
      program.value // Remove EitherT -> returns [Monitored[...]]
        .value // Remove IorT -> returns Read[Ior[...]]
        .run(publicMap) // Remove ReaderT -> returns Stated[Either[...]]
        .run(myShip) // Remove StateT  -> returns Base[(Ship, Either[...])]
        .run // Remove WriterT -> returns (Chain[Logs], (Ship, Either[...]))

    // 4. Inspect the results
    val (logs, (finalShip, outcome)) = result

    println("--- MISSION DEBRIEF ---")
    outcome match
      case Ior.Left(fatal) =>
        println(s"CRITICAL FAILURE: ${fatal.toList.map(_.message).mkString("[", ",", "]")}")
      case Ior.Right(_) =>
        println(s"SUCCESS: Mission Accomplished for ${finalShip.name}")
      case Ior.Both(warn, _) =>
        println(s"SUCCESS WITH WARNINGS: ${warn.toList.map(_.message).mkString("[", ",", "]")}")

    println("\n--- REDACTED LOGS ---")
    logs.toList.foreach(log => println(log.msg))

    println(s"\n--- FINAL SHIP STATUS ---")
    println(s"Fuel remaining: ${finalShip.fuel}")
