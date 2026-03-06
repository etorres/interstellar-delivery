# Interstellar Fleet: Secure Observability Stack
A production-grade demonstration of __Typelevel Scala 2026__, showcasing how to build a mission-critical system with distributed tracing, reified logging, and multi-layered security using __MTL (Monad Transformer Library)__.

## Project Vision

In an interstellar fleet, data is as valuable as fuel. This project solves the "Three Pillars" problem for enterprise applications:

1. __Tracing:__ End-to-end visibility from HTTP to background workers using `otel4s`.
2. __Security:__ Automatic redaction of classified coordinates in audit logs via `MTL Censor`.
3. __Resilience:__ Typed error handling that distinguishes between recoverable warnings and fatal engine failures.

---

## The Tech Stack

* __Core:__ [Cats Effect](https://typelevel.org/cats-effect/) & [Cats MTL](https://typelevel.org/cats-mtl/)
* __Observability:__ [Otel4s](https://typelevel.org/otel4s/) (OpenTelemetry for Scala)
* __Logging:__ [Log4cats](https://typelevel.org/log4cats/) backed by Log4j2 (Dual-stream XML configuration)
* __API:__ [Http4s](https://http4s.org/) with Trace Middleware

---

## Architecture: The "Mission Stack"

The project utilizes a __Just-In-Time Transformer Stack__ to handle complex security requirements without polluting the global `IO` context.

```scala 3
type MissionStack[A] = WriterT[IorT[IO, Chain[CustomsWarning], *], Chain[LogRecord], A]
```

Key Components:

* __Dual-Stream Factory:__ Simultaneously sends raw logs to the console for SREs and captures logs as data for the audit trail.
* __The SecretOps Sandbox:__ A security boundary that catches fatal errors, redacts sensitive information, and flushes a clean audit trail before re-raising exceptions.
* __KindTransformer Bridge:__ A custom bridge that allows the `Otel4s` Tracer to tunnel through transformer layers.

---

## Quick Start

### Prerequisites

* Docker (for Jaeger & OpenTelemetry Collector)
* JDK 25+
* sbt 1.9+

1. Launch the Infrastructure

```shell
docker-compose up -d  # Starts Jaeger at http://localhost:16686
```

2. Run the Fleet


```shell
sbt run
```

3. Execute a Secret Mission

```shell
curl -X POST http://localhost:8080/order \
  -H "Content-Type: application/json" \
  -d '{"planetName": "Mars", "cargo": "Classified-ID-999"}'
```

---

## Verification

* __Live Logs:__ See immediate `INFO` logs in your terminal with raw data.
* __Audit Logs:__ Check `logs/audit.log` to see the redacted version (`Classified-ID-***`).
* __Jaeger:__ Open the UI to see the full trace, including the internal logic of the `ShippingService` and `CustomsService`.

---

## Lessons Learned

* __MTL > Manual Passing:__ Using `Ask` and `Stateful` keeps service signatures clean and testable.
* __Logs as Data:__ Reifying logs allows for powerful post-processing (redaction, enrichment) that isn't possible with side-effecting loggers.
* __Explicit Bridges:__ The 2026 Typelevel ecosystem favors explicit `KindTransformers` over "magic" implicits, leading to faster compile times and better error messages.

---

## Safe travels, Commander.

_For architectural questions, please refer to the Troubleshooting Guide or open a sub-space transmission (GitHub Issue)._

---

## Cheat sheet 

```shell
curl -s http://localhost:8080/fleet\?limit\=100 | jq .
```

```json
{
  "status": {
    "Fleet-Voyager-1": 120,
    "Fleet-Voyager-2": 120,
    "Fleet-Voyager-3": 120
  },
  "limit": 100
}
```

```shell
curl -X POST http://localhost:8080/order \
  -H "Content-Type: application/json" \
  -d '{"planetName": "Jupiter", "cargo": "Fuel Crystals"}'
```

```json
{  
  "status": "Accepted",
  "message": "Order for Jupiter dispatched to fleet."
}
```

```shell
curl -X POST http://localhost:8080/order \
  -H "Content-Type: application/json" \
  -d '{"planetName": "Mars", "cargo": "Supplies"}'
```

```json
{  
  "status": "Accepted",
  "message": "Order for Mars dispatched to fleet."
}
```

Illegal cargo: Plutonium

Problematic cargo: Unlicensed Space Grapes

### Find the Traces:

Go to http://localhost:16686.

Select __interstellar-fleet__ under Service.

Click Find Traces.

You should see the `POST /order` root span and the child `api.receive-order` span created by the `ShippingService`.