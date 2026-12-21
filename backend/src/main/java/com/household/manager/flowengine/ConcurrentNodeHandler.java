package com.household.manager.flowengine;

/**
 * Action node whose work may run in parallel with its siblings (typically a slow device call).
 *
 * <p>When several such nodes are queued at the same time in one run (fan-out), the engine runs them
 * concurrently and waits for all of them before it continues, so one unreachable device can no longer
 * delay every device after it. Each call still runs under the flow's audit actor and run trace.
 * Implementations must be thread-safe and must not depend on the order of their siblings.
 */
public interface ConcurrentNodeHandler extends NodeHandler {
}
