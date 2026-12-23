package com.tomatolive.order;

import static com.tomatolive.order.OrderStateMachine.Role.*;
import static com.tomatolive.order.OrderStateMachine.Status.*;
import static com.tomatolive.order.OrderStateMachine.canTransition;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class OrderStateMachineTest {
    @Test void happyPath() {
        assertTrue(canTransition(PLACED, ACCEPTED, RESTAURANT, true));
        assertTrue(canTransition(ACCEPTED, READY, RESTAURANT, true));
        assertTrue(canTransition(READY, PICKED_UP, RIDER, true));
        assertTrue(canTransition(PICKED_UP, DELIVERED, RIDER, true));
    }
    @Test void acceptanceNeedsVerifiedPayment() {
        assertFalse(canTransition(PLACED, ACCEPTED, RESTAURANT, false));
    }
    @Test void cancellationRules() {
        assertTrue(canTransition(PLACED, CANCELLED, CUSTOMER, false));
        assertFalse(canTransition(ACCEPTED, CANCELLED, CUSTOMER, true));
        assertTrue(canTransition(READY, CANCELLED, ADMIN, true));
        assertFalse(canTransition(PICKED_UP, CANCELLED, ADMIN, true));
    }
    @Test void terminalStatesAreFinal() {
        for (var from : new OrderStateMachine.Status[] {DELIVERED, CANCELLED})
            for (var to : OrderStateMachine.Status.values())
                for (var role : OrderStateMachine.Role.values())
                    assertFalse(canTransition(from, to, role, true));
    }
}
