package com.tomato.live.entity;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Order lifecycle state machine.
 * Legal forward path: PLACED -> ACCEPTED -> READY -> PICKED_UP -> DELIVERED.
 * Cancellation is permitted from PLACED, ACCEPTED, or READY (never after PICKED_UP).
 */
public enum OrderStatus {
    PLACED,
    ACCEPTED,
    READY,
    PICKED_UP,
    DELIVERED,
    CANCELLED;

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(OrderStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(PLACED, EnumSet.of(ACCEPTED, CANCELLED));
        ALLOWED_TRANSITIONS.put(ACCEPTED, EnumSet.of(READY, CANCELLED));
        ALLOWED_TRANSITIONS.put(READY, EnumSet.of(PICKED_UP, CANCELLED));
        ALLOWED_TRANSITIONS.put(PICKED_UP, EnumSet.of(DELIVERED));
        ALLOWED_TRANSITIONS.put(DELIVERED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED_TRANSITIONS.put(CANCELLED, EnumSet.noneOf(OrderStatus.class));
    }

    public boolean canTransitionTo(OrderStatus target) {
        if (target == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(this, EnumSet.noneOf(OrderStatus.class)).contains(target);
    }

    public Set<OrderStatus> allowedNextStates() {
        return ALLOWED_TRANSITIONS.getOrDefault(this, EnumSet.noneOf(OrderStatus.class));
    }
}
