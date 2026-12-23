package com.tomatolive.order;

/** Pure transition rules. Ownership checks belong to the calling service. */
public final class OrderStateMachine {
    public enum Status { PLACED, ACCEPTED, READY, PICKED_UP, DELIVERED, CANCELLED }
    public enum Role { CUSTOMER, RESTAURANT, RIDER, ADMIN }

    private OrderStateMachine() {}

    public static boolean canTransition(Status from, Status to, Role role, boolean paymentVerified) {
        return switch (to) {
            case ACCEPTED -> from == Status.PLACED && role == Role.RESTAURANT && paymentVerified;
            case READY -> from == Status.ACCEPTED && role == Role.RESTAURANT;
            case PICKED_UP -> from == Status.READY && role == Role.RIDER;
            case DELIVERED -> from == Status.PICKED_UP && role == Role.RIDER;
            // Customer: before acceptance. Restaurant and admin: any time before pickup.
            case CANCELLED -> switch (from) {
                case PLACED -> role != Role.RIDER;
                case ACCEPTED, READY -> role == Role.RESTAURANT || role == Role.ADMIN;
                case PICKED_UP, DELIVERED, CANCELLED -> false;
            };
            case PLACED -> false;
        };
    }
}
