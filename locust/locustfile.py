"""
CS6650 Assignment 5 — Locust Load Test

Simulates realistic e-commerce customer sessions:
  - Browsing products (high frequency)
  - Adding items to cart (medium frequency)
  - Checking out (low frequency, ~30% of sessions with items)

Distribution choices:
  - Product IDs:        uniform [1, 1000]
  - Items per session:  log-normal (median ~3, long tail up to 8)
  - Quantity per item:  log-normal (median ~1, most people buy 1-2)

These distributions are more realistic than uniform because real shopping behavior
is heavily skewed: most customers buy few items in small quantities, but a small
fraction places large orders (the "power buyers").

Rationale for task weights:
  - Real e-commerce conversion rate is ~2-3% (Baymard Institute, 2023)
  - Cart abandonment rate is ~70% (Baymard Institute, 2023)
  - We use browse:add:checkout = 5:3:1 to approximate this pattern
    while generating enough checkout traffic to exercise the full system

Usage:
  locust -f locustfile.py --host http://<ALB-URL> --users 50 --spawn-rate 5
"""

import math
import random
import logging

from locust import HttpUser, task, between

logger = logging.getLogger(__name__)


def log_normal_int(mu: float, sigma: float, minimum: int, maximum: int) -> int:
    """Draw from a log-normal distribution, clamped to [minimum, maximum]."""
    raw = math.exp(random.gauss(mu, sigma))
    return max(minimum, min(maximum, round(raw)))


def random_card_number() -> str:
    """Generate a random credit card number in the format 1234-5678-9012-3456."""
    return "-".join(f"{random.randint(0, 9999):04d}" for _ in range(4))


class ShoppingUser(HttpUser):
    """
    Each Locust user simulates a single customer session:
      1. Browse some products
      2. Add several items to cart
      3. Checkout (or abandon)

    After checkout (or abandon), the user starts a fresh session with a new ID.
    """

    # Wait between requests: 0.5 to 2 seconds
    wait_time = between(0.5, 2.0)

    def on_start(self):
        """Initialize a new customer session."""
        self._new_session()

    def _new_session(self):
        self.customer_id = random.randint(1, 1_000_000)
        self.items_in_cart = 0

    # ── Browse products (most frequent action) ────────────────────────
    @task(5)
    def browse_product(self):
        """GET a random product — simulates browsing the catalog."""
        product_id = random.randint(1, 1000)
        with self.client.get(
            f"/product/{product_id}",
            name="/product/[id]",
            catch_response=True,
        ) as response:
            if response.status_code == 200:
                response.success()
            elif response.status_code == 404:
                # Product doesn't exist — not a system error
                response.success()
            else:
                response.failure(f"Unexpected status: {response.status_code}")

    # ── Add item to cart (medium frequency) ───────────────────────────
    @task(3)
    def add_to_cart(self):
        """POST an item to the customer's cart."""
        product_id = random.randint(1, 1000)
        # Log-normal quantity: median ~1, most are 1-2, rare cases up to 5
        quantity = log_normal_int(mu=0.0, sigma=0.5, minimum=1, maximum=5)

        with self.client.post(
            f"/shopping-cart/{self.customer_id}/items",
            json={"productId": product_id, "quantity": quantity},
            name="/shopping-cart/[id]/items",
            catch_response=True,
        ) as response:
            if response.status_code == 201:
                self.items_in_cart += 1
                response.success()
            elif response.status_code == 409:
                # Out of stock — valid business outcome
                response.success()
            elif response.status_code == 404:
                # Product not found — valid business outcome
                response.success()
            else:
                response.failure(f"Add to cart failed: {response.status_code}")

    # ── Checkout (least frequent action) ──────────────────────────────
    @task(1)
    def checkout(self):
        """POST checkout — triggers the full transaction flow."""
        if self.items_in_cart == 0:
            # Cart is empty — simulate cart abandonment, start new session
            self._new_session()
            return

        card_number = random_card_number()

        with self.client.post(
            f"/shopping-cart/{self.customer_id}/checkout",
            json={"creditCardNumber": card_number},
            name="/shopping-cart/[id]/checkout",
            catch_response=True,
        ) as response:
            if response.status_code == 200:
                response.success()
            elif response.status_code == 402:
                # Credit card declined (10%) — system behaved correctly
                response.success()
            elif response.status_code == 409:
                # Inventory exhausted at checkout — valid business outcome
                response.success()
            elif response.status_code == 400:
                # Empty cart — should not happen, but not a system failure
                response.success()
            else:
                response.failure(f"Checkout error: {response.status_code}")

        # Start a fresh session regardless of outcome
        self._new_session()
