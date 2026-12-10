package com.splittle.ai.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Represents a directed settlement transfer between two group members in integer minor units.
 */
public record Transfer(UUID from, UUID to, long amountMoneyUnits) {

    public Transfer {
        Objects.requireNonNull(from, "from must not be null");
        Objects.requireNonNull(to, "to must not be null");
        if (from.equals(to)) {
            throw new IllegalArgumentException("from and to must be different users");
        }
        if (amountMoneyUnits <= 0) {
            throw new IllegalArgumentException("amountMoneyUnits must be positive");
        }
    }
}
