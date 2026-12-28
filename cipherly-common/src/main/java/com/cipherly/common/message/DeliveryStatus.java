package com.cipherly.common.message;

/** Declared in the order a message moves through them: SENT, then DELIVERED, then READ. */
public enum DeliveryStatus {
    SENT,
    DELIVERED,
    READ;

    /** Status only moves forward, so a READ message can never go back to DELIVERED. */
    public boolean canAdvanceTo(DeliveryStatus next) {
        return next.compareTo(this) > 0;
    }
}
