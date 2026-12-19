#!/usr/bin/env bash
set -euo pipefail

# Configurable paths (allow overriding in fixture tests without touching real reports)
CORE_CSV="${CORE_CSV:-sm-core/target/site/jacoco/jacoco.csv}"
SHOP_CSV="${SHOP_CSV:-sm-shop/target/site/jacoco/jacoco.csv}"
ROOT_POM="${ROOT_POM:-pom.xml}"
CORE_POM="${CORE_POM:-sm-core/pom.xml}"
SHOP_POM="${SHOP_POM:-sm-shop/pom.xml}"
SUMMARY_FILE="${SUMMARY_FILE:-${GITHUB_STEP_SUMMARY:-}}"
STRICT_CLASS_GATE="${STRICT_CLASS_GATE:-false}"

# Extract decimal threshold property (e.g., .30 -> 30.0) from a Maven pom.xml
read_pom_pct() {
  local pom_file="$1"
  local tag="$2"
  local fallback="$3"
  if [[ ! -f "$pom_file" ]]; then
    echo "$fallback"
    return
  fi
  local raw
  raw=$(awk -v tag="$tag" '
    match($0, "<" tag ">[[:space:]]*([0-9]*\\.?[0-9]+)[[:space:]]*</" tag ">", m) {
      print m[1]; exit
    }
  ' "$pom_file" 2>/dev/null || true)
  if [[ -z "$raw" ]]; then
    # Fallback for non-gawk (POSIX awk)
    raw=$(sed -n "s/.*<${tag}>\s*\([0-9]*\.\?[0-9]\+\)\s*<\/${tag}>.*/\1/p" "$pom_file" | head -n 1)
  fi
  if [[ -z "$raw" ]]; then
    echo "$fallback"
  else
    awk -v v="$raw" 'BEGIN { printf "%.2f", (v + 0) * 100 }'
  fi
}

ROOT_LINE_MIN=$(read_pom_pct "$ROOT_POM" "coverage.lines" "30.00")
ROOT_BRANCH_MIN=$(read_pom_pct "$ROOT_POM" "coverage.branches" "37.00")
CORE_LINE_MIN=$(read_pom_pct "$CORE_POM" "coverage.lines" "$ROOT_LINE_MIN")
CORE_BRANCH_MIN=$(read_pom_pct "$CORE_POM" "coverage.branches" "$ROOT_BRANCH_MIN")
SHOP_LINE_MIN=$(read_pom_pct "$SHOP_POM" "coverage.lines" "$ROOT_LINE_MIN")
SHOP_BRANCH_MIN=$(read_pom_pct "$SHOP_POM" "coverage.branches" "$ROOT_BRANCH_MIN")

GATE_FAILED=0

append_summary() {
  if [[ -n "$SUMMARY_FILE" ]]; then
    printf "%s\n" "$1" >> "$SUMMARY_FILE"
  fi
}

# Validate CSV exists and has at least 1 data row (besides header)
csv_has_data() {
  local csv_file="$1"
  if [[ ! -f "$csv_file" || ! -s "$csv_file" ]]; then
    return 1
  fi
  local lines
  lines=$(wc -l < "$csv_file")
  [[ "$lines" -ge 2 ]]
}

# Evaluate a single exact package.class from a JaCoCo CSV (independent of row order)
# Output format: STATUS|LINE_COV|LINE_TOT|LINE_PCT|BRANCH_COV|BRANCH_TOT|BRANCH_PCT
eval_exact_class() {
  local csv_file="$1"
  local fqcn="$2"
  local line_min="$3"

  if ! csv_has_data "$csv_file"; then
    echo "ERROR|0|0|N/A|0|0|N/A"
    return
  fi

  awk -F',' -v target="$fqcn" -v lmin="$line_min" '
    NR == 1 { next }
    {
      gsub(/\r/, "", $0)
      key = $2 "." $3
      if (key == target) {
        found = 1
        l_miss = $8 + 0
        l_cov  = $9 + 0
        l_tot  = l_miss + l_cov
        b_miss = $6 + 0
        b_cov  = $7 + 0
        b_tot  = b_miss + b_cov
        l_pct  = (l_tot > 0) ? (l_cov * 100.0 / l_tot) : 0.0
        b_pct  = (b_tot > 0) ? (b_cov * 100.0 / b_tot) : 0.0
        status = (l_tot == 0) ? "UNKNOWN" : ((l_pct + 0.0001 >= lmin + 0) ? "PASS" : "FAIL")
        printf "%s|%d|%d|%.1f%%|%d|%d|%.1f%%\n", status, l_cov, l_tot, l_pct, b_cov, b_tot, b_pct
        exit
      }
    }
    END {
      if (!found) {
        printf "UNKNOWN|0|0|N/A|0|0|N/A\n"
      }
    }
  ' "$csv_file"
}

# Evaluate overall module coverage from a JaCoCo CSV against pom.xml thresholds
# Output format: STATUS|LINE_COV|LINE_TOT|LINE_PCT|BRANCH_COV|BRANCH_TOT|BRANCH_PCT
eval_module() {
  local csv_file="$1"
  local line_min="$2"
  local branch_min="$3"

  if ! csv_has_data "$csv_file"; then
    echo "ERROR|0|0|N/A|0|0|N/A"
    return
  fi

  awk -F',' -v lmin="$line_min" -v bmin="$branch_min" '
    NR == 1 { next }
    {
      gsub(/\r/, "", $0)
      l_miss += $8 + 0
      l_cov  += $9 + 0
      b_miss += $6 + 0
      b_cov  += $7 + 0
      rows++
    }
    END {
      l_tot = l_miss + l_cov
      b_tot = b_miss + b_cov
      if (rows == 0 || l_tot == 0) {
        printf "ERROR|0|0|N/A|0|0|N/A\n"
        exit
      }
      l_pct = l_cov * 100.0 / l_tot
      b_pct = (b_tot > 0) ? (b_cov * 100.0 / b_tot) : 100.0
      status = ((l_pct + 0.0001 >= lmin + 0) && (b_pct + 0.0001 >= bmin + 0)) ? "PASS" : "FAIL"
      printf "%s|%d|%d|%.2f%%|%d|%d|%.2f%%\n", status, l_cov, l_tot, l_pct, b_cov, b_tot, b_pct
    }
  ' "$csv_file"
}

status_badge() {
  case "$1" in
    PASS)    echo "✅ PASS" ;;
    FAIL)    echo "❌ FAIL" ;;
    UNKNOWN) echo "⚠️ UNKNOWN" ;;
    *)       echo "🚨 ERROR" ;;
  esac
}

# 1. Evaluate Key Classes (OrderServiceImpl & ShoppingCartFacadeImpl)
ORD_RES=$(eval_exact_class "$CORE_CSV" "com.salesmanager.core.business.services.order.OrderServiceImpl" "$ROOT_LINE_MIN")
CRT_RES=$(eval_exact_class "$SHOP_CSV" "com.salesmanager.shop.store.controller.shoppingCart.facade.ShoppingCartFacadeImpl" "$ROOT_LINE_MIN")

IFS='|' read -r ORD_ST ORD_LC ORD_LT ORD_LP ORD_BC ORD_BT ORD_BP <<< "$ORD_RES"
IFS='|' read -r CRT_ST CRT_LC CRT_LT CRT_LP CRT_BC CRT_BT CRT_BP <<< "$CRT_RES"

echo "=== CLASS COVERAGE (Benchmark: >= ${ROOT_LINE_MIN}% lines from pom.xml) ==="
printf "%-24s : %s (%s/%s lines, %s/%s branches) [%s]\n" "OrderServiceImpl" "$ORD_LP" "$ORD_LC" "$ORD_LT" "$ORD_BC" "$ORD_BT" "$ORD_ST"
printf "%-24s : %s (%s/%s lines, %s/%s branches) [%s]\n" "ShoppingCartFacadeImpl" "$CRT_LP" "$CRT_LC" "$CRT_LT" "$CRT_BC" "$CRT_BT" "$CRT_ST"

if [[ "$ORD_ST" == "ERROR" || "$CRT_ST" == "ERROR" ]]; then
  GATE_FAILED=1
fi
if [[ "$STRICT_CLASS_GATE" == "true" ]]; then
  if [[ "$ORD_ST" != "PASS" || "$CRT_ST" != "PASS" ]]; then
    GATE_FAILED=1
  fi
fi

# 2. Evaluate Module-Level Gates (using actual sm-core/pom.xml & sm-shop/pom.xml thresholds)
CORE_MOD_RES=$(eval_module "$CORE_CSV" "$CORE_LINE_MIN" "$CORE_BRANCH_MIN")
SHOP_MOD_RES=$(eval_module "$SHOP_CSV" "$SHOP_LINE_MIN" "$SHOP_BRANCH_MIN")

IFS='|' read -r CM_ST CM_LC CM_LT CM_LP CM_BC CM_BT CM_BP <<< "$CORE_MOD_RES"
IFS='|' read -r SM_ST SM_LC SM_LT SM_LP SM_BC SM_BT SM_BP <<< "$SHOP_MOD_RES"

echo ""
echo "=== MODULE COVERAGE GATE ==="
printf "sm-core : Lines %s (%s/%s, min %s%%) | Branches %s (%s/%s, min %s%%) [%s]\n" "$CM_LP" "$CM_LC" "$CM_LT" "$CORE_LINE_MIN" "$CM_BP" "$CM_BC" "$CM_BT" "$CORE_BRANCH_MIN" "$CM_ST"
printf "sm-shop : Lines %s (%s/%s, min %s%%) | Branches %s (%s/%s, min %s%%) [%s]\n" "$SM_LP" "$SM_LC" "$SM_LT" "$SHOP_LINE_MIN" "$SM_BP" "$SM_BC" "$SM_BT" "$SHOP_BRANCH_MIN" "$SM_ST"

if [[ "$CM_ST" != "PASS" || "$SM_ST" != "PASS" ]]; then
  GATE_FAILED=1
fi

# 3. Publish Full Breakdown to GitHub Step Summary (if configured)
append_summary "## 📊 Unit Test & JaCoCo Coverage Summary"
append_summary ""
append_summary "- **Framework**: JUnit 5 (Jupiter) + Mockito + AssertJ"
append_summary "- **Coverage Tool**: JaCoCo Maven Plugin 0.8.8"
append_summary "- **Configured Thresholds**: Root benchmark \`${ROOT_LINE_MIN}%\` lines / \`${ROOT_BRANCH_MIN}%\` branches | \`sm-core\` module \`${CORE_LINE_MIN}%\` / \`${CORE_BRANCH_MIN}%\` | \`sm-shop\` module \`${SHOP_LINE_MIN}%\` / \`${SHOP_BRANCH_MIN}%\`"
append_summary ""
append_summary "### 🛡️ Module Coverage Gate"
append_summary "| Module | Line Coverage (Threshold) | Branch Coverage (Threshold) | Status |"
append_summary "| :--- | :---: | :---: | :---: |"
append_summary "| sm-core | ${CM_LC}/${CM_LT} (${CM_LP}, min ${CORE_LINE_MIN}%) | ${CM_BC}/${CM_BT} (${CM_BP}, min ${CORE_BRANCH_MIN}%) | $(status_badge "$CM_ST") |"
append_summary "| sm-shop | ${SM_LC}/${SM_LT} (${SM_LP}, min ${SHOP_LINE_MIN}%) | ${SM_BC}/${SM_BT} (${SM_BP}, min ${SHOP_BRANCH_MIN}%) | $(status_badge "$SM_ST") |"
append_summary ""
append_summary "### 📈 Target Services & Facades Coverage Breakdown (Benchmark: >= ${ROOT_LINE_MIN}% lines)"
append_summary "| Module | Target Class | Line Coverage | Branch Coverage | Status |"
append_summary "| :--- | :--- | :---: | :---: | :---: |"

CORE_TARGETS=(
  "com.salesmanager.core.business.services.order.OrderServiceImpl"
  "com.salesmanager.core.business.services.catalog.category.CategoryServiceImpl"
  "com.salesmanager.core.business.services.catalog.product.ProductServiceImpl"
  "com.salesmanager.core.business.services.catalog.inventory.ProductInventoryServiceImpl"
  "com.salesmanager.core.business.services.catalog.product.availability.ProductAvailabilityServiceImpl"
  "com.salesmanager.core.business.services.customer.CustomerServiceImpl"
  "com.salesmanager.core.business.services.customer.attribute.CustomerAttributeServiceImpl"
  "com.salesmanager.core.business.services.customer.optin.CustomerOptinServiceImpl"
  "com.salesmanager.core.business.services.customer.review.CustomerReviewServiceImpl"
  "com.salesmanager.core.business.services.payments.PaymentServiceImpl"
  "com.salesmanager.core.business.utils.ProductPriceUtils"
  "com.salesmanager.core.business.utils.DataUtils"
)

for fqcn in "${CORE_TARGETS[@]}"; do
  res=$(eval_exact_class "$CORE_CSV" "$fqcn" "$ROOT_LINE_MIN")
  IFS='|' read -r st lc lt lp bc bt bp <<< "$res"
  simple="${fqcn##*.}"
  append_summary "| sm-core | \`${simple}\` | ${lc} / ${lt} (${lp}) | ${bc} / ${bt} (${bp}) | $(status_badge "$st") |"
done

SHOP_TARGETS=(
  "com.salesmanager.shop.store.controller.shoppingCart.facade.ShoppingCartFacadeImpl"
  "com.salesmanager.shop.store.facade.customer.CustomerFacadeImpl"
  "com.salesmanager.shop.store.controller.customer.facade.CustomerFacadeImpl"
  "com.salesmanager.shop.store.facade.payment.PaymentConfigurationFacadeImpl"
  "com.salesmanager.shop.store.facade.product.ProductInventoryFacadeImpl"
  "com.salesmanager.shop.store.security.JWTTokenUtil"
  "com.salesmanager.shop.store.security.customer.JWTCustomerAuthenticationManager"
  "com.salesmanager.shop.store.security.admin.JWTAdminAuthenticationManager"
  "com.salesmanager.shop.store.controller.security.facade.SecurityFacadeImpl"
  "com.salesmanager.shop.store.api.v1.user.AuthenticateUserApi"
  "com.salesmanager.shop.utils.AuthorizationUtils"
)

for fqcn in "${SHOP_TARGETS[@]}"; do
  res=$(eval_exact_class "$SHOP_CSV" "$fqcn" "$ROOT_LINE_MIN")
  IFS='|' read -r st lc lt lp bc bt bp <<< "$res"
  pkg="${fqcn%.*}"
  simple="${fqcn##*.}"
  label="${simple}"
  if [[ "$simple" == "CustomerFacadeImpl" ]]; then
    label="${simple} (${pkg##*.})"
  fi
  append_summary "| sm-shop | \`${label}\` | ${lc} / ${lt} (${lp}) | ${bc} / ${bt} (${bp}) | $(status_badge "$st") |"
done

if [[ "$GATE_FAILED" -ne 0 ]]; then
  echo ""
  echo "Coverage gate FAILED! See details above." >&2
  exit 1
fi

echo ""
echo "Coverage gate PASSED."
exit 0
