package com.splittle.ai.domain;

import com.splittle.ai.domain.ReceiptMathVerifier.DiscrepancyType;
import com.splittle.ai.domain.ReceiptMathVerifier.ReceiptAmounts;
import com.splittle.ai.domain.ReceiptMathVerifier.ReceiptLineItem;
import com.splittle.ai.domain.ReceiptMathVerifier.ReceiptVerificationResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReceiptMathVerifierTest {

    private final ReceiptMathVerifier verifier = new ReceiptMathVerifier();

    @Test
    void verify_exactReceiptWithTaxAndDiscount_isValidWithZeroDiscrepancies() {
        ReceiptAmounts receipt = new ReceiptAmounts(
                List.of(
                        new ReceiptLineItem("Paneer Tikka", 32_000L),
                        new ReceiptLineItem("Naan x2", 12_000L),
                        new ReceiptLineItem("Lassi", 6_000L)
                ),
                50_000L,
                2_500L,
                5_000L,
                47_500L
        );

        ReceiptVerificationResult result = verifier.verify(receipt);

        assertTrue(result.valid());
        assertEquals(50_000L, result.lineItemsSumMoneyUnits());
        assertEquals(0L, result.subtotalDiscrepancyMoneyUnits());
        assertEquals(47_500L, result.expectedGrandTotalMoneyUnits());
        assertEquals(0L, result.grandTotalDiscrepancyMoneyUnits());
        assertTrue(result.discrepancies().isEmpty());
    }

    @Test
    void verify_offByOneMoneyUnitSubtotal_reportsExactSignedDiscrepancy() {
        ReceiptAmounts receipt = new ReceiptAmounts(
                List.of(
                        new ReceiptLineItem("Coffee", 5_000L),
                        new ReceiptLineItem("Sandwich", 5_001L)
                ),
                10_000L,
                500L,
                0L,
                10_500L
        );

        ReceiptVerificationResult result = verifier.verify(receipt);

        assertFalse(result.valid());
        assertEquals(10_001L, result.lineItemsSumMoneyUnits());
        assertEquals(1L, result.subtotalDiscrepancyMoneyUnits());
        assertEquals(0L, result.grandTotalDiscrepancyMoneyUnits());
        assertEquals(1, result.discrepancies().size());
        assertEquals(DiscrepancyType.SUBTOTAL_MISMATCH, result.discrepancies().get(0).type());
        assertEquals(1L, result.discrepancies().get(0).discrepancyMoneyUnits());
    }

    @Test
    void verify_offByOneMoneyUnitGrandTotal_reportsExactNegativeDiscrepancy() {
        ReceiptAmounts receipt = new ReceiptAmounts(
                List.of(new ReceiptLineItem("Meal", 10_000L)),
                10_000L,
                1_800L,
                0L,
                11_801L
        );

        ReceiptVerificationResult result = verifier.verify(receipt);

        assertFalse(result.valid());
        assertEquals(0L, result.subtotalDiscrepancyMoneyUnits());
        assertEquals(11_800L, result.expectedGrandTotalMoneyUnits());
        assertEquals(-1L, result.grandTotalDiscrepancyMoneyUnits());
        assertEquals(1, result.discrepancies().size());
        assertEquals(DiscrepancyType.GRAND_TOTAL_MISMATCH, result.discrepancies().get(0).type());
        assertEquals(-1L, result.discrepancies().get(0).discrepancyMoneyUnits());
    }

    @Test
    void verify_bothSubtotalAndGrandTotalMismatched_reportsBothDiscrepancies() {
        ReceiptAmounts receipt = new ReceiptAmounts(
                List.of(new ReceiptLineItem("Item", 9_999L)),
                10_000L,
                500L,
                100L,
                10_399L
        );

        ReceiptVerificationResult result = verifier.verify(receipt);

        assertFalse(result.valid());
        assertEquals(-1L, result.subtotalDiscrepancyMoneyUnits());
        assertEquals(1L, result.grandTotalDiscrepancyMoneyUnits());
        assertEquals(2, result.discrepancies().size());
    }

    @Test
    void verify_zeroValues_areAllowed() {
        ReceiptAmounts receipt = new ReceiptAmounts(List.of(), 0L, 0L, 0L, 0L);

        ReceiptVerificationResult result = verifier.verify(receipt);

        assertTrue(result.valid());
        assertEquals(0L, result.lineItemsSumMoneyUnits());
    }

    @Test
    void verify_rejectsNullAndNegativeMoneyInputs() {
        assertThrows(IllegalArgumentException.class, () -> verifier.verify(null));
        assertThrows(IllegalArgumentException.class, () -> verifier.verify(
                new ReceiptAmounts(List.of(new ReceiptLineItem("Bad", -1L)), 0L, 0L, 0L, 0L)));
        assertThrows(IllegalArgumentException.class, () -> verifier.verify(
                new ReceiptAmounts(List.of(), -1L, 0L, 0L, 0L)));
        assertThrows(IllegalArgumentException.class, () -> verifier.verify(
                new ReceiptAmounts(List.of(), 0L, -1L, 0L, 0L)));
        assertThrows(IllegalArgumentException.class, () -> verifier.verify(
                new ReceiptAmounts(List.of(), 0L, 0L, -1L, 0L)));
        assertThrows(IllegalArgumentException.class, () -> verifier.verify(
                new ReceiptAmounts(List.of(), 0L, 0L, 0L, -1L)));
    }
}
