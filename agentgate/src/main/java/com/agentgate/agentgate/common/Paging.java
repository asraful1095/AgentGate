package com.agentgate.agentgate.common;

/** Shared bounds for page/size request parameters. */
public final class Paging {

    public static final int MAX_SIZE = 200;

    private Paging() {
    }

    public static int page(int page) {
        if (page < 0) {
            throw new IllegalArgumentException("page must be >= 0");
        }
        return page;
    }

    public static int size(int size) {
        if (size < 1 || size > MAX_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_SIZE);
        }
        return size;
    }
}
