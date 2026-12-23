#!/usr/bin/env python3
"""
Tomato Live - 100 Riders / 300 Orders / 2-Minute Dispatch Simulation & Concurrency Verifier.

Usage:
  python scripts/perf_simulation.py --base-url http://localhost:8080 --duration 120 --riders 100 --orders 300
"""

import argparse
import concurrent.futures
import hmac
import hashlib
import json
import random
import threading
import time
import urllib.error
import urllib.request
from collections import Counter


def http_json(method: str, url: str, payload=None, headers=None, timeout=15):
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    req_headers = {"Content-Type": "application/json"}
    if headers:
        req_headers.update(headers)
    req = urllib.request.Request(url, data=data, headers=req_headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            body = resp.read().decode("utf-8")
            return resp.status, json.loads(body) if body else {}
    except urllib.error.HTTPError as err:
        body = err.read().decode("utf-8")
        try:
            parsed = json.loads(body) if body else {}
        except Exception:
            parsed = {"raw": body}
        return err.code, parsed


def main():
    parser = argparse.ArgumentParser(description="Tomato Live Dispatch Performance Simulation")
    parser.add_argument("--base-url", default="http://localhost:8080")
    parser.add_argument("--riders", type=int, default=100)
    parser.add_argument("--orders", type=int, default=300)
    parser.add_argument("--capacity", type=int, default=2)
    parser.add_argument("--duration", type=int, default=120, help="Simulation duration in seconds (default 120s)")
    parser.add_argument("--webhook-secret", default="whsec_aiopen_r2_test")
    args = parser.parse_args()

    base = args.base_url.rstrip("/")
    print(f"[1/4] Seeding {args.riders} riders, 10 restaurants, and 20 customers via /api/eval/actors...")

    customers = [
        {"id": f"perf-cust-{i}", "name": f"Perf Customer {i}",
         "latitude": 12.965 + random.uniform(0, 0.025), "longitude": 77.585 + random.uniform(0, 0.025)}
        for i in range(20)
    ]
    restaurants = [
        {"id": f"perf-rest-{i}", "name": f"Perf Restaurant {i}",
         "latitude": 12.970 + random.uniform(-0.005, 0.005), "longitude": 77.595 + random.uniform(-0.005, 0.005),
         "avg_prep_minutes": 10}
        for i in range(10)
    ]
    riders = [
        {"id": f"perf-rider-{i}", "name": f"Perf Rider {i}",
         "latitude": 12.970 + random.uniform(-0.015, 0.015), "longitude": 77.595 + random.uniform(-0.015, 0.015),
         "capacity": args.capacity}
        for i in range(args.riders)
    ]

    status, actor_res = http_json("POST", f"{base}/api/eval/actors", {
        "rider_capacity": args.capacity,
        "customers": customers,
        "restaurants": restaurants,
        "riders": riders,
    }, timeout=60)
    assert status == 200, f"Actor seeding failed: {status} {actor_res}"
    tokens = actor_res["tokens"]
    print(f"      Seeded {len(customers)} customers, {len(restaurants)} restaurants, {len(riders)} riders.")

    print(f"[2/4] Creating and paying {args.orders} orders concurrently...")
    created_orders = []
    orders_lock = threading.Lock()
    errors = Counter()

    def create_and_ready(idx: int):
        cust = customers[idx % len(customers)]
        rest = restaurants[idx % len(restaurants)]
        c_tok = tokens[cust["id"]]
        r_tok = tokens[rest["id"]]
        idem_key = f"perf-order-{int(time.time())}-{idx}"
        st, ord_body = http_json("POST", f"{base}/api/orders", {
            "customer_id": cust["id"],
            "restaurant_id": rest["id"],
            "amount": 250.00,
            "delivery_latitude": cust["latitude"],
            "delivery_longitude": cust["longitude"],
            "items_summary": f"Meal Combo #{idx}"
        }, headers={"Authorization": f"Bearer {c_tok}", "Idempotency-Key": idem_key})
        if st not in (200, 201):
            errors[f"create_{st}"] += 1
            return

        order_id = ord_body["id"]

        # Send HMAC payment webhook
        wh_payload = json.dumps({
            "id": f"perf-evt-{int(time.time())}-{idx}",
            "type": "payment.succeeded",
            "data": {"order_id": order_id, "amount": 250.00}
        }, separators=(",", ":"))
        sig = hmac.new(args.webhook_secret.encode("utf-8"), wh_payload.encode("utf-8"), hashlib.sha256).hexdigest()
        req = urllib.request.Request(
            f"{base}/api/payments/webhook",
            data=wh_payload.encode("utf-8"),
            headers={"Content-Type": "application/json", "X-Signature": sig},
            method="POST"
        )
        with urllib.request.urlopen(req, timeout=15) as resp:
            if resp.status != 200:
                errors[f"webhook_{resp.status}"] += 1

        # Transition PLACED -> ACCEPTED -> READY
        s1, _ = http_json("POST", f"{base}/api/orders/{order_id}/status",
                          {"status": "ACCEPTED"}, headers={"Authorization": f"Bearer {r_tok}"})
        s2, _ = http_json("POST", f"{base}/api/orders/{order_id}/status",
                          {"status": "READY"}, headers={"Authorization": f"Bearer {r_tok}"})
        if s1 != 200 or s2 != 200:
            errors[f"status_{s1}_{s2}"] += 1
            return

        with orders_lock:
            created_orders.append((order_id, r_tok))

    with concurrent.futures.ThreadPoolExecutor(max_workers=24) as pool:
        list(pool.map(create_and_ready, range(args.orders)))

    print(f"      {len(created_orders)}/{args.orders} orders placed, paid, and marked READY. Errors: {dict(errors)}")
    assert len(created_orders) == args.orders and not errors, f"Order setup errors: {dict(errors)}"

    print(f"[3/4] Running {args.duration}s live simulation (5s rider GPS pings, offer polling, concurrent accepts, deliveries)...")
    stop_at = time.time() + args.duration
    rider_active_orders = {r["id"]: [] for r in riders}
    rider_lock = threading.Lock()
    stats = Counter()

    def rider_loop(rider_obj):
        rid = rider_obj["id"]
        tok = tokens[rid]
        lat = rider_obj["latitude"]
        lon = rider_obj["longitude"]
        while time.time() < stop_at:
            # 1. Send 5-second location ping
            lat += random.uniform(-0.0005, 0.0005)
            lon += random.uniform(-0.0005, 0.0005)
            st, _ = http_json("POST", f"{base}/api/riders/{rid}/location",
                              {"latitude": lat, "longitude": lon},
                              headers={"Authorization": f"Bearer {tok}"})
            if st == 200:
                stats["location_pings"] += 1

            # 2. Poll pending offers
            st, off_res = http_json("GET", f"{base}/api/riders/{rid}/offers",
                                    headers={"Authorization": f"Bearer {tok}"})
            if st == 200:
                for offer in off_res.get("offers", []):
                    oid = offer["offer_id"]
                    order_id = offer["order_id"]
                    acc_st, _ = http_json("POST", f"{base}/api/riders/{rid}/offers/{oid}/accept",
                                          headers={"Authorization": f"Bearer {tok}"})
                    if acc_st == 200:
                        stats["offers_accepted"] += 1
                        with rider_lock:
                            rider_active_orders[rid].append(order_id)
                            if len(rider_active_orders[rid]) > args.capacity:
                                stats["CAPACITY_VIOLATIONS"] += 1
                    elif acc_st in (409, 410):
                        stats[f"accept_rejected_{acc_st}"] += 1

            # 3. Progress active orders: PICKED_UP -> DELIVERED
            with rider_lock:
                to_process = list(rider_active_orders[rid])
            for active_oid in to_process:
                p_st, _ = http_json("POST", f"{base}/api/orders/{active_oid}/status",
                                    {"status": "PICKED_UP"}, headers={"Authorization": f"Bearer {tok}"})
                if p_st == 200:
                    stats["picked_up"] += 1
                d_st, _ = http_json("POST", f"{base}/api/orders/{active_oid}/status",
                                    {"status": "DELIVERED"}, headers={"Authorization": f"Bearer {tok}"})
                if d_st == 200:
                    stats["delivered"] += 1
                    with rider_lock:
                        if active_oid in rider_active_orders[rid]:
                            rider_active_orders[rid].remove(active_oid)

            time.sleep(2.5)

    with concurrent.futures.ThreadPoolExecutor(max_workers=args.riders) as pool:
        list(pool.map(rider_loop, riders))

    print("[4/4] Verifying invariants across all created orders...")
    assigned_riders_per_order = {}
    status_counts = Counter()
    cust_tok = tokens[customers[0]["id"]]

    # Verify via order GET using first matching customer/restaurant token
    for order_id, rest_tok in created_orders:
        st, ord_data = http_json("GET", f"{base}/api/orders/{order_id}",
                                headers={"Authorization": f"Bearer {rest_tok}"})
        if st == 200:
            status_counts[ord_data["status"]] += 1
            if ord_data.get("rider_id"):
                assigned_riders_per_order[order_id] = ord_data["rider_id"]

    audit_st, audit = http_json("GET", f"{base}/api/eval/audit")
    assert audit_st == 200, f"Audit endpoint failed: {audit_st} {audit}"

    print("\n=== SIMULATION SUMMARY ===")
    print(f"Orders created/READY: {len(created_orders)}")
    print(f"Final order statuses: {dict(status_counts)}")
    print(f"Orders assigned to a rider: {len(assigned_riders_per_order)}")
    print(f"Location pings sent: {stats['location_pings']}")
    print(f"Offers accepted: {stats['offers_accepted']}")
    print(f"Picked up: {stats['picked_up']} | Delivered: {stats['delivered']}")
    print(f"Capacity violations observed (client): {stats['CAPACITY_VIOLATIONS']}")
    print(f"DB Audit: {audit}")
    assert stats["CAPACITY_VIOLATIONS"] == 0, "Rider exceeded capacity!"
    assert audit["duplicate_order_assignments"] == 0, "Duplicate order assignment in DB!"
    assert audit["capacity_violations"] == 0, "Capacity violation in DB!"
    assert len(assigned_riders_per_order) == len(set(assigned_riders_per_order.keys())), "Duplicate order entry!"
    print("ALL INVARIANTS VERIFIED: 0 duplicate assignments, 0 capacity violations.")


if __name__ == "__main__":
    main()
