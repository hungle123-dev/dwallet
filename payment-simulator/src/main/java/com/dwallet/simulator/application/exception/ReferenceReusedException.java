package com.dwallet.simulator.application.exception;

public final class ReferenceReusedException extends RuntimeException {

    public ReferenceReusedException() {
        super("Reference was already used for a different payment");
    }

}
