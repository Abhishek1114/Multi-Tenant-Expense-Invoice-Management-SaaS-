package com.yourapp.expenseinvoice.common.exception;

/** 409 via the existing ApiException handler: the action is illegal in the entity's current state. */
public class InvalidStateTransitionException extends ConflictException {
    public InvalidStateTransitionException(String entity, String from, String to) {
        super(entity + " cannot move from " + from + " to " + to);
    }
    public InvalidStateTransitionException(String message) {
        super(message);
    }
}
