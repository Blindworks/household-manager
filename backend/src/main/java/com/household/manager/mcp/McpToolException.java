package com.household.manager.mcp;

/** A tool failure whose message is safe to hand to the model. */
public class McpToolException extends RuntimeException {

    public McpToolException(String message) {
        super(message);
    }
}
