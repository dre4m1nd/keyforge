package com.keyforge.common;

public class DeniedException extends ApiException {

    private final Denial denial;

    public DeniedException(ErrorCode errorCode, String detail, Denial denial) {
        super(errorCode, detail);
        this.denial = denial;
    }

    public Denial denial() {
        return denial;
    }
}
