# TO-DO list:

* show me how to implement that "Remote Refill" logic, where the monitor can actually modify a worker's private state from the outside
* Would you like me to generate a clean, final version of the entire project's structure as a GitHub-style repository layout so you can organize your files?


Find the Traces:
Go to http://localhost:16686.

Select interstellar-fleet under Service.

Click Find Traces.

You should see your api.receive-order root span and the child shipping.deliver span created by your ShippingService.

