package com.household.manager.mcp;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** One tool offered to remote MCP clients such as Grok in the car. */
public interface McpTool {

    String name();

    String description();

    /** JSON schema of the arguments. */
    ObjectNode inputSchema();

    /**
     * Runs the tool. Returns the text shown to the model. Throws
     * {@link McpToolException} for an answer the model should see as an error.
     */
    String call(JsonNode arguments);
}
