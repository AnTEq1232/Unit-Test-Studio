import type { Framework } from "../api/types";

/** Code opened by the "Sample file" button, one file for each framework. */
export const SAMPLES: Record<Framework, { name: string; code: string }> = {
  JAVA_JUNIT5: {
    name: "DiscountCalculator.java",
    code: `package com.shop.pricing;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class DiscountCalculator {

    private final CustomerRepository customers;

    public DiscountCalculator(CustomerRepository customers) {
        this.customers = customers;
    }

    public BigDecimal priceFor(long customerId, BigDecimal price) {
        if (price == null) {
            throw new IllegalArgumentException("Price is required");
        }
        if (price.signum() < 0) {
            throw new IllegalArgumentException("Price cannot be negative");
        }

        int orders = customers.countOrders(customerId);
        BigDecimal rate = rateFor(orders);
        return price.multiply(BigDecimal.ONE.subtract(rate))
                .setScale(2, RoundingMode.HALF_UP);
    }

    // Loyal customers pay less.
    private BigDecimal rateFor(int orders) {
        if (orders >= 50) return new BigDecimal("0.15");
        if (orders >= 10) return new BigDecimal("0.05");
        return BigDecimal.ZERO;
    }
}

interface CustomerRepository {

    int countOrders(long customerId);
}
`,
  },
  TS_VITEST: {
    name: "parsePrice.ts",
    code: `// Turns what a person typed into an amount in cents.
export function parsePrice(input: string): number {
  const cleaned = input.trim().replace(/\\s/g, "").replace(",", ".");

  if (cleaned === "") {
    throw new Error("Price is empty");
  }
  if (!/^\\d+(\\.\\d{1,2})?$/.test(cleaned)) {
    throw new Error(\`Not a price: \${input}\`);
  }

  return Math.round(Number(cleaned) * 100);
}
`,
  },
};
