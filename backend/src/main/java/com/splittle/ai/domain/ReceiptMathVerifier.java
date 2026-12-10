package com.splittle.ai.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Verifies deterministic receipt arithmetic in integer minor units (moneyUnits).
 */
public final class ReceiptMathVerifier {

    public enum DiscrepancyType {
        SUBTOTAL_MISMATCH,
        GRAND_TOTAL_MISMATCH
    }

    public record ReceiptLineItem(String name, long amountMoneyUnits) {
    }

    public record ReceiptAmounts(
            List<ReceiptLineItem> lineItems,
            long subtotalMoneyUnits,
            long taxMoneyUnits,
            long discountMoneyUnits,
            long grandTotalMoneyUnits) {
    }

    public record MathDiscrepancy(
            DiscrepancyType type,
            long expectedMoneyUnits,
            long actualMoneyUnits,
            long discrepancyMoneyUnits,
            String message) {
    }

    public record ReceiptVerificationResult(
            boolean valid,
            long lineItemsSumMoneyUnits,
            long subtotalDiscrepancyMoneyUnits,
            long expectedGrandTotalMoneyUnits,
            long grandTotalDiscrepancyMoneyUnits,
            List<MathDiscrepancy> discrepancies) {
    }

    /**
     * Checks {@code SUM(lineItems) == subtotalMoneyUnits} and
     * {@code subtotalMoneyUnits + taxMoneyUnits - discountMoneyUnits == grandTotalMoneyUnits},
     * returning exact signed discrepancies in moneyUnits.
     */
    public ReceiptVerificationResult verify(ReceiptAmounts receipt) {
        if (receipt == null || receipt.lineItems() == null) {
            throw new IllegalArgumentException("receipt and lineItems must not be null");
        }
        requireNonNegative(receipt.subtotalMoneyUnits(), "subtotalMoneyUnits");
        requireNonNegative(receipt.taxMoneyUnits(), "taxMoneyUnits");
        requireNonNegative(receipt.discountMoneyUnits(), "discountMoneyUnits");
        requireNonNegative(receipt.grandTotalMoneyUnits(), "grandTotalMoneyUnits");

        long lineItemsSum = 0L;
        for (ReceiptLineItem item : receipt.lineItems()) {
            if (item == null || item.name() == null) {
                throw new IllegalArgumentException("lineItems must not contain null items or names");
            }
            requireNonNegative(item.amountMoneyUnits(), "lineItem.amountMoneyUnits");
            lineItemsSum = Math.addExact(lineItemsSum, item.amountMoneyUnits());
        }

        long subtotalDiscrepancy = Math.subtractExact(lineItemsSum, receipt.subtotalMoneyUnits());
        long expectedGrandTotal = Math.subtractExact(
                Math.addExact(receipt.subtotalMoneyUnits(), receipt.taxMoneyUnits()),
                receipt.discountMoneyUnits());
        long grandTotalDiscrepancy = Math.subtractExact(expectedGrandTotal, receipt.grandTotalMoneyUnits());

        List<MathDiscrepancy> discrepancies = new ArrayList<>(2);
        if (subtotalDiscrepancy != 0L) {
            discrepancies.add(new MathDiscrepancy(
                    DiscrepancyType.SUBTOTAL_MISMATCH,
                    lineItemsSum,
                    receipt.subtotalMoneyUnits(),
                    subtotalDiscrepancy,
                    "Line items sum (" + lineItemsSum + ") differs from subtotal ("
                            + receipt.subtotalMoneyUnits() + ") by " + subtotalDiscrepancy + " moneyUnits"));
        }
        if (grandTotalDiscrepancy != 0L) {
            discrepancies.add(new MathDiscrepancy(
                    DiscrepancyType.GRAND_TOTAL_MISMATCH,
                    expectedGrandTotal,
                    receipt.grandTotalMoneyUnits(),
                    grandTotalDiscrepancy,
                    "Expected grand total (" + expectedGrandTotal + ") differs from receipt grand total ("
                            + receipt.grandTotalMoneyUnits() + ") by " + grandTotalDiscrepancy + " moneyUnits"));
        }

        return new ReceiptVerificationResult(
                discrepancies.isEmpty(),
                lineItemsSum,
                subtotalDiscrepancy,
                expectedGrandTotal,
                grandTotalDiscrepancy,
                List.copyOf(discrepancies));
    }

    private static void requireNonNegative(long value, String fieldName) {
        if (value < 0L) {
            throw new IllegalArgumentException(fieldName + " must not be negative: " + value);
        }
    }
}
