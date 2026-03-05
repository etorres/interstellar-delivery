# Mastering Functional Capabilities with Cats-MTL: A Galactic Guide

Functional programming often leads us to "Monad Transformer Stacks." While powerful, these stacks can become rigid and hard to test. __Cats-MTL__ offers a better way: __Capability Traits__. Instead of saying what our stack is, we describe what it can do.

## 1. The Core Capabilities

In our __Interstellar Delivery System__, we used the six primary typeclasses of `cats-mtl`.

| Capability  | Purpose                | In Our Project                                                                 |
|-------------|------------------------|--------------------------------------------------------------------------------|
| `Ask`       | Read-only config       | Accessing the StarMap for planet coordinates.                                  |
| `Local`     | Scoped config          | Overriding the map to use "Secret Bases" for one specific mission.             |
| `Tell`      | Unidirectional logging | Emitting DeliveryEvents (audit logs) without affecting logic.                  |
| `Listen`    | Log eavesdropping      | Monitoring logs to intercept or redact information.                            |
| `Censor`    | Log modification       | Redacting sensitive coordinates from logs before they are finalized.           |
| `Stateful`  | Read/Write state       | Tracking the Ship fuel and location throughout a journey.                      |
| `Chronicle` | Partial success        | Handling "Customs": warnings for minor issues, fatal errors for illegal cargo. |

---

## 2. The Architecture: Tagless Final + MTL

The "Win" of this project was writing services that don't know about `IO`, `ReaderT`, or `StateT`.

### The Service Layer

Our `ShippingService` only asked for the _abilities_ it needed. This makes the code self-documenting and highly restricted:

```scala 3
class ShippingService[F[_]](using 
  A: Ask[F, StarMap], 
  S: Stateful[F, Ship], 
  T: Tell[F, Chain[DeliveryEvent]]
) { ... }
```

If a developer tries to modify the `StarMap` here, the code won't compile because `Ask` only allows reading. This is __Least Privilege__ applied to code.

---

## 3. The "Gotchas" and Solutions

During development, we encountered three classic MTL hurdles:

### A. The Transformer Sandwich (IorT vs EitherT)

We initially used `EitherT` for error handling, but `Chronicle` failed to compile.

* __The Lesson__: `Chronicle` requires a data type that supports "Both" (Error + Success). We swapped `EitherT` for `IorT` to allow the system to keep moving while accumulating warnings.

### B. The Handle/Raise vs MonadError Conflict

We tried to catch `Throwable` using `MonadError`, but our stack was defined to handle `Chain[CustomsWarning]`.

* __The Lesson__: Use `Handle[F, E]` and `Raise[F, E]`. They are more granular than `MonadError`. They allow you to handle specific business errors (`CustomsWarning`) separately from system exceptions.

### C. The Double-Logging Trap

Using `Listen` to redact logs resulted in messages appearing twice.

* __The Lesson__: `Listen` does not consume logs. To modify the stream, use `Censor`. It applies a function to the log buffer before it reaches the parent context, ensuring sensitive data is never actually written to the final output.

---

## 4. Testing: The MTL Superpower

Perhaps the most significant advantage is how we tested the logic. We didn't need a single "Mock" object. Instead, we used a simple _State_ __Monad__ in our unit tests.

By defining how `State[TestState, A]` behaves as an `Ask` or a `Tell`, we were able to:

1. Initialize a "World" (`TestState`).
2. Run the logic.
3. Assert against the final, immutable `TestState`.

This makes tests __deterministic, fast, and free of side effects__.

---

## 5. Final Workflow: The Monad Stack

Finally, we wired everything together in the `Main` entry point. While our business logic is "capability-based," our execution is still a "Stack":

1. `IorT` (Top layer) for Chronicle/Errors.
2. `ReaderT` for the Map environment.
3. `StateT` for the Ship’s physical state.
4. `WriterT` (Bottom layer) for the Log collection.

---

## Conclusion

`cats-mtl` takes some time to click, but once it does, it changes how you think about software. You stop building "objects" and start building __composable requirements__.

We have successfully built a "Galactic Delivery System" that demonstrates the full power of the Typelevel stack:

* __Cats-MTL__: For clean, testable business logic and capability-based DI.
* __Cats-Effect__: For managing mutable state (_Ref_) and concurrent execution (_IO_).
* __FS2__: For managing the flow of data, backpressure, and the worker-pool pattern.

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
---

Find the Traces:

Go to http://localhost:16686.

Select __interstellar-fleet__ under Service.

Click Find Traces.

You should see the `POST /order` root span and the child `api.receive-order` span created by the `ShippingService`.