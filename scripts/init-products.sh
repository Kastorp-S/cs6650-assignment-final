#!/usr/bin/env bash
# =========================================================================
# init-products.sh — Load 1000 random products into the Product Service
#
# Usage:  ./scripts/init-products.sh [base-url]
# Default base-url: http://localhost:8081
#
# Run this AFTER all containers are healthy:
#   docker compose up -d
#   sleep 15  # wait for services to start
#   ./scripts/init-products.sh
# =========================================================================

set -euo pipefail

BASE_URL="${1:-http://localhost:8081}"
TOTAL_PRODUCTS=1000

echo "============================================================"
echo "Loading ${TOTAL_PRODUCTS} products into ${BASE_URL}"
echo "============================================================"

MANUFACTURERS=("Acme" "GlobalTech" "MegaCorp" "NovaStar" "PrimeLine"
               "CoreBrand" "UltraFit" "AquaVibe" "SteelMax" "BrightPath")

SUCCESS=0
FAIL=0

for i in $(seq 1 ${TOTAL_PRODUCTS}); do
    # Random SKU: 10 uppercase alphanumeric characters
    # SKU=$(cat /dev/urandom | LC_ALL=C tr -dc 'A-Z0-9' | head -c 10)
    SKU=$(LC_ALL=C tr -dc 'A-Z0-9' < /dev/urandom | head -c 10 || true)
    SKU=${SKU:-ABC1234567}

    # Random manufacturer from the list
    MANUFACTURER=${MANUFACTURERS[$((RANDOM % ${#MANUFACTURERS[@]}))]}

    # Random categoryId: [1, 100000]
    CATEGORY_ID=$(( (RANDOM % 100000) + 1 ))

    # Random weight: [1000, 10000] grams
    WEIGHT=$(( (RANDOM % 9001) + 1000 ))

    # Random someOtherId: [1, 1000000]
    SOME_OTHER_ID=$(( (RANDOM % 1000000) + 1 ))

    HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" \
        -X POST "${BASE_URL}/product" \
        -H "Content-Type: application/json" \
        -d "{
            \"productId\": ${i},
            \"sku\": \"${SKU}\",
            \"manufacturer\": \"${MANUFACTURER}\",
            \"categoryId\": ${CATEGORY_ID},
            \"weight\": ${WEIGHT},
            \"someOtherId\": ${SOME_OTHER_ID}
        }")

    if [ "${HTTP_CODE}" = "201" ]; then
        SUCCESS=$((SUCCESS + 1))
    else
        FAIL=$((FAIL + 1))
        echo "  WARN: product ${i} returned HTTP ${HTTP_CODE}"
    fi

    # Progress indicator every 100 products
    if [ $((i % 100)) -eq 0 ]; then
        echo "  Progress: ${i}/${TOTAL_PRODUCTS} (success=${SUCCESS}, fail=${FAIL})"
    fi
done

echo "============================================================"
echo "Done. Success: ${SUCCESS}, Failed: ${FAIL}"
echo "============================================================"
