# CS6650 Assignment 5 — Phase-by-Phase Code Notes

## Overview

This document describes what was built in each phase, the design decisions made,
and the known issues that need attention before deployment.

**Total: 45 Java files, 67 files overall, 6 Maven modules + Locust + scripts.**

---

## Phase 1 — Foundation: Parent POM + common + database-node

### What was built

| Module | Files | Purpose |
|--------|:-----:|---------|
| `pom.xml` (root) | 1 | Parent POM: Spring Boot 3.3.5, Java 17, lists all 6 modules |
| `common/` | 12 | Shared DTOs, config, and utility classes used by all services |
| `database-node/` | 17 | Distributed KV database from A4 + new transaction endpoints |

### Key new files (not in A4)

**`common/src/.../util/BusyWaitUtil.java`**
CPU-intensive math loop + 1KB memory allocations. Capped at ~1MB to prevent OOM.
Directly based on the assignment appendix example. Unlike `Thread.sleep`, this
actually consumes CPU and memory, which is required to trigger ECS auto-scaling.

**`common/src/.../util/DelayUtil.java`**
Two modes: uniform [100,1000]ms (basic) and log-normal μ=5.3, σ=0.8 (2 bonus points).
Log-normal parameters chosen so P50≈200ms and P99≈1200ms — this models real-world
latency where most requests are fast but a few hit contention (locks, GC, cache misses).

**`common/src/.../client/KvDbClient.java`**
HTTP client wrapping `PUT /kv` and `GET /kv` plus the three transaction endpoints.
Handles JSON serialization: Java objects → JSON string → stored as KV `value` field.
On read, the JSON string is deserialized back to the requested Java type.

**`database-node/src/.../controller/TransactionController.java`**
Three new POST endpoints (`/db/begin_transaction`, `/db/end_transaction`,
`/db/abort_transaction`). They only generate a UUID and print a structured log
message — no real isolation or locking. The purpose is to show correct placement
of transaction boundaries in the checkout flow.

### Files carried from A4 (unchanged)

All files under `database-node/` except `TransactionController.java` and the POM.
This includes `KvController`, `InternalController`, `KvService`,
`LeaderFollowerService`, `LeaderlessService`, `VersionService`, `InMemoryKvStore`,
`KvStore`, the three replication coordinators, and `InternalNodeClient`.

### Known issues

1. **`NodeConfig.fromEnv()` bypasses Spring DI**: Reads `System.getenv()` directly.
   This works but is inconsistent with the `@Value` pattern used in microservices.
   Keeping it unchanged to avoid breaking A4's docker-compose environment variable
   naming. Not a functional issue.

2. **No `DELETE /kv` endpoint**: The KV database can only PUT (create/overwrite) and
   GET. To "clear" a shopping cart after checkout, we overwrite it with an empty cart
   object rather than deleting the key. Functional but wastes a small amount of storage.

---

## Phase 2 — Downstream Services: CCA + Warehouse

### What was built

| Module | Files | Purpose |
|--------|:-----:|---------|
| `cca-service/` | 5 | Credit Card Authorizer (90% approve / 10% decline mock) |
| `warehouse-service/` | 9 | Hybrid HTTP + RabbitMQ service with in-memory inventory |

### CCA Service

Minimal change from A3. The only addition is `DelayUtil.simulateBusinessLogic()`
at the top of the authorize endpoint. All existing logic (90/10 split, card number
validation, dual route support) is preserved.

### Warehouse Service — major upgrade

**A3 state**: Pure RabbitMQ consumer (`@RabbitListener`), no HTTP endpoints, no inventory.

**A5 state**: Three communication patterns as required by the assignment:

| Endpoint | Pattern | Purpose |
|----------|---------|---------|
| `GET /warehouse/inventory/{productId}` | Synchronous HTTP | Soft inventory check during add-to-cart |
| `POST /warehouse/reserve` | Synchronous HTTP | Atomic reserve during checkout (can fail) |
| `POST /warehouse/release` | Synchronous HTTP | Compensating action after checkout rollback |
| Ship request via `ship-order` queue | Async RabbitMQ | Fire-and-forget after successful checkout |

**`InventoryManager.java`** — core new class:
- `ConcurrentHashMap<Long, AtomicInteger>` for thread-safe inventory tracking.
- Lazy initialization: `computeIfAbsent(productId, k -> new AtomicInteger(100))`.
- `reserve()` uses a CAS (Compare-And-Swap) loop instead of `addAndGet + rollback`
  to avoid a brief negative-stock window under extreme concurrency.
- `release()` simply `addAndGet(quantity)` — no CAS needed for additions.
- `ship()` currently only logs (stock already decremented by `reserve()`).

**`WarehouseController.java`** — `reserve` does all-or-nothing batch reservation:
if item 3 of 5 fails, items 1-2 are automatically rolled back before returning 409.

### Known issues

3. **Warehouse `reserve` is all-or-nothing but not atomic across concurrent requests**:
   Two concurrent checkouts could both pass the stock check for the same product if
   they interleave between the CAS iterations. In practice this is extremely unlikely
   with 1000 products and 100 units each, but in theory could lead to overselling by
   1-2 units in pathological race conditions. A real system would use database locks.

4. **`ShipMessage` is defined in both `warehouse-service` and `shoppingcart-service`**:
   Ideally it should be in `common/`, but that would make `common` depend on Spring
   AMQP for the Jackson type hints. The two definitions have identical JSON field names,
   so RabbitMQ serialization/deserialization works correctly across services. If this
   becomes a maintenance burden, move it to `common/` and add `jackson-databind` there.

5. **Warehouse has no persistent storage**: If the container restarts, all inventory
   resets to 100 per product on next access. This is per assignment spec ("in-memory
   tracking"), but means Locust test runs are not resumable across restarts.

---

## Phase 3 — Core Business Logic: Product + ShoppingCart

### What was built

| Module | Files | Purpose |
|--------|:-----:|---------|
| `product-service/` | 6 | Product catalog backed by KV database |
| `shoppingcart-service/` | 12 | Orchestrates both use cases (add-to-cart + checkout) |

### Product Service

Rebuilt from the A2 shell. Two endpoints:

- `POST /product` — Stores product in KV DB as `product:{id}` → JSON. Validates
  weight range [1000, 10000] grams. Used by `init-products.sh` to load 1000 products.
- `GET /product/{productId}` — Reads from KV DB and returns the full product JSON.
  Called by ShoppingCart during add-to-cart to get the weight for shipping calculation.

### ShoppingCart Service — the orchestrator

This is the most complex service, coordinating four external dependencies:

```
ShoppingCart Service
    ├─ Product Service (HTTP)  → get product weight
    ├─ Warehouse (HTTP)        → check inventory, reserve, release
    ├─ CCA (HTTP)              → authorize credit card
    ├─ KV Database (HTTP)      → read/write carts and orders, transactions
    └─ RabbitMQ (AMQP)         → publish ship messages
```

**`ShoppingCartController.java`** — "Add Item to Cart" use case:
1. Validate input (productId > 0, quantity > 0)
2. GET product weight from Product Service
3. GET inventory from Warehouse (soft check, no decrement)
4. Load or create cart from KV DB
5. Add item with calculated total weight
6. PUT updated cart back to KV DB

**`CheckoutController.java`** — "Checkout" use case with transaction boundaries:
1. Load cart from KV DB
2. `POST /db/begin_transaction` → get transaction_id
3. `POST /warehouse/reserve` → reserve all items
   - FAIL → `abort_transaction` → return 409
4. `POST /credit-card-authorizer/authorize`
   - DECLINE → `abort_transaction` + `POST /warehouse/release` → return 402
5. PUT order to KV DB as `order:{uuid}`
6. `POST /db/end_transaction`
7. Publish ship message to RabbitMQ (outside transaction)
8. Clear cart in KV DB

**Client classes**:
- `ProductServiceClient` — fetches product weight via JSON parsing
- `WarehouseServiceClient` — inventory check, reserve (with error handling for 409),
  release (compensating action)

### Known issues

6. **No concurrent cart modification protection**: If two requests add items to the
   same customer's cart simultaneously, one update will be lost (last-write-wins on
   the KV DB). This doesn't happen in practice because Locust assigns unique customer
   IDs per session, but the limitation should be noted in the report.

7. **KvDbClient creates a new RestTemplate per instance**: Each controller creates its
   own `KvDbClient` with a private `RestTemplate`. In a production system these should
   be Spring-managed singletons with connection pooling. For this assignment the
   concurrency level is low enough that this doesn't cause connection exhaustion.

8. **CheckoutController credit card field naming**: The Locust script sends
   `creditCardNumber` (camelCase) but the CCA expects `credit_card_number`
   (snake_case). The `CheckoutController` maps correctly when calling CCA, but
   verify that the Locust request body field name matches what `CheckoutRequest`
   record expects. **Action needed**: Ensure the Jackson deserialization works for
   the `creditCardNumber` field in `CheckoutRequest`. If Spring's default mapping
   doesn't handle this, add `@JsonProperty("creditCardNumber")` or change the
   record field name.

9. **Product Service `productIdCounter` is in-memory**: If the service restarts,
   the counter resets to 1. With 1000 pre-loaded products using IDs 1-1000, new
   POSTs after restart could generate conflicting IDs. The `updateAndGet` logic
   in the controller partially mitigates this but only for IDs seen in that
   session. For this assignment this is acceptable since products are loaded once.

---

## Phase 4 — Testing, Orchestration, Scripts

### What was built

| File | Purpose |
|------|---------|
| `locust/locustfile.py` | Locust load test simulating customer shopping sessions |
| `locust/requirements.txt` | Python dependency (locust >= 2.20) |
| `docker-compose.yml` | 11-container local environment (4 services + 6 DB nodes + RabbitMQ) |
| `scripts/init-products.sh` | Loads 1000 random products via curl |
| `.gitignore` | Excludes build output, IDE files, Terraform state |

### Locust script design

**Task weights**: browse:add-to-cart:checkout = 5:3:1

Rationale: Real e-commerce conversion rates are 2-3% of visits
(Baymard Institute). Cart abandonment is ~70%. Our 5:3:1 ratio means roughly
55% of actions are browsing, 33% are add-to-cart, 11% are checkout attempts.
This is more aggressive than reality (to generate meaningful checkout load)
but preserves the qualitative shape of real traffic.

**Distribution choices**:
- Product IDs: uniform [1, 1000] — all products equally likely
- Quantity per item: log-normal (median ~1, max 5) — most people buy 1
- Items per session: emergent from task weights (~3 adds per checkout)

**Decline handling**: 402 responses from CCA are marked as `response.success()`
in Locust — these are correct business outcomes, not system failures.

### Docker Compose design

11 containers, designed for a 16GB MacBook:
- Each JVM limited to 256MB (`-Xmx256m`)
- Each container limited to 384MB (`deploy.resources.limits.memory`)
- RabbitMQ gets 512MB
- KV clusters use N=3 (not N=5) to save memory
- Total memory footprint: ~4.5GB

**Database configuration rationale**:
- Product cluster: W=3, R=1 — strong write consistency because products are
  loaded once and read many times. W=N ensures all replicas are consistent
  before the init script completes.
- Cart cluster: W=1, R=1 — fast writes because carts are updated frequently
  during shopping sessions. Eventual consistency is acceptable because each
  cart is accessed by only one customer.

---

## Things NOT Yet Implemented (TODO)

### Must-do before submission

10. **Terraform configuration**: The `terraform/` directory is not yet created.
    Needed: ECS task definitions for all services, ALB with path-based routing,
    ECS auto-scaling policies (CPU for Product/CCA, memory for ShoppingCart/Warehouse),
    ECR repositories, security groups, VPC. Can reuse A3's Terraform structure
    as a starting point, expanding it for the KV clusters and auto-scaling.

11. **Auto-scaling configuration**: The assignment requires two different scaling
    metrics. Suggested split:
    - Product Service + CCA → scale on CPU utilization (target 60%)
    - ShoppingCart + Warehouse → scale on memory utilization (target 70%)
    - Max instances per service: 3 (hard requirement)

12. **Relative Frequency Assumptions document**: Must be submitted separately
    to Canvas before the main deadline. Should include:
    - Browse:add-to-cart:checkout ratio with justification
    - Read/write ratios per service
    - Database choice justification (LF vs Leaderless, W/R values)
    - CAP deprioritization argument (recommend: deprioritize strict Consistency)

### Nice-to-have improvements

13. **Health check endpoints need standardization**: Some services have `/health`,
    others have `/service-name/health`. The ALB health check path should be
    consistent across all services. Recommend: just `/health` everywhere.

14. **Connection pooling for RestTemplate**: Currently each client creates its own
    `RestTemplate`. Under Locust load this could exhaust ephemeral ports. Fix:
    configure `HttpComponentsClientHttpRequestFactory` with connection pool size,
    or switch to WebClient.

15. **Graceful shutdown for Warehouse**: The `@PreDestroy` method logs statistics
    but doesn't wait for in-flight RabbitMQ messages to complete. Add
    `spring.lifecycle.timeout-per-shutdown-phase=30s` to application.yml.

16. **Move ShipMessage to common module**: Currently duplicated in
    `warehouse-service` and `shoppingcart-service`. Both definitions have
    identical JSON field structure so cross-service deserialization works, but
    having a single source of truth would be cleaner.

---

## Quick Start (Local Development)

```bash
# 1. Build all Docker images
docker compose build

# 2. Start the full stack (11 containers)
docker compose up -d

# 3. Wait for services to be healthy (~15-20 seconds)
sleep 20

# 4. Load 1000 products into the database
chmod +x scripts/init-products.sh
./scripts/init-products.sh

# 5. Verify manually
curl http://localhost:8081/product/1          # Product Service
curl http://localhost:8082/warehouse/inventory/1  # Warehouse
curl http://localhost:8080/health             # ShoppingCart

# 6. Run Locust load test
cd locust
pip install -r requirements.txt
locust -f locustfile.py --host http://localhost:8080 --users 10 --spawn-rate 2
# Open http://localhost:8089 for the Locust web UI

# 7. Stop everything
docker compose down
```

---

## File Inventory

```
cs6650-assignment5/                    (67 files total)
├── pom.xml                            Parent POM
├── .gitignore
├── docker-compose.yml                 11-container orchestration
│
├── common/                            (12 files)
│   ├── pom.xml
│   └── src/main/java/com/cs6650/common/
│       ├── client/KvDbClient.java         ★ NEW
│       ├── config/NodeConfig.java         from A4
│       ├── dto/GetResponse.java           from A4
│       ├── dto/PutRequest.java            from A4
│       ├── dto/PutResponse.java           from A4
│       ├── dto/ReplicationPutRequest.java from A4
│       ├── model/NodeRole.java            from A4
│       ├── model/VersionedValue.java      from A4
│       ├── util/BusyWaitUtil.java         ★ NEW
│       ├── util/DelayUtil.java            ★ NEW
│       └── util/SleepUtil.java            from A4
│
├── database-node/                     (17 files)
│   ├── pom.xml, Dockerfile
│   └── src/main/java/com/cs6650/databasenode/
│       ├── controller/TransactionController.java  ★ NEW
│       └── (all other files from A4)
│
├── product-service/                   (6 files)
│   ├── pom.xml, Dockerfile
│   └── src/main/java/com/cs6650/product/
│       ├── Product.java                   ★ rebuilt from A2
│       ├── ProductController.java         ★ rebuilt from A2
│       └── ProductServiceApplication.java ★ NEW
│
├── shoppingcart-service/              (12 files)
│   ├── pom.xml, Dockerfile
│   └── src/main/java/com/cs6650/shoppingcart/
│       ├── ShoppingCartController.java    ★ NEW (add-to-cart use case)
│       ├── CheckoutController.java        ★ rebuilt from A3
│       ├── RmqConfig.java                 from A3
│       ├── ShoppingCartServiceApplication.java ★ NEW
│       ├── client/ProductServiceClient.java    ★ NEW
│       ├── client/WarehouseServiceClient.java  ★ NEW
│       ├── model/CartItem.java            ★ NEW
│       ├── model/ShoppingCart.java         ★ NEW
│       └── model/ShipMessage.java         ★ NEW
│
├── warehouse-service/                 (9 files)
│   ├── pom.xml, Dockerfile
│   └── src/main/java/com/cs6650/warehouse/
│       ├── WarehouseController.java       ★ NEW (HTTP endpoints)
│       ├── InventoryManager.java          ★ NEW (CAS-based inventory)
│       ├── WarehouseListener.java         adapted from A3
│       ├── RabbitConfig.java              from A3
│       ├── ShipMessage.java               ★ NEW
│       └── WarehouseServiceApplication.java ★ NEW
│
├── cca-service/                       (5 files)
│   ├── pom.xml, Dockerfile
│   └── src/main/java/com/cs6650/ccaservice/
│       ├── CcaController.java             adapted from A3
│       └── CcaServiceApplication.java     from A3
│
├── locust/                            (2 files)
│   ├── locustfile.py                  ★ NEW
│   └── requirements.txt               ★ NEW
│
└── scripts/                           (1 file)
    └── init-products.sh               ★ NEW
```

★ NEW = written for A5  |  "from A3/A4" = carried over with minimal changes
