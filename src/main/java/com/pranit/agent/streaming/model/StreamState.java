package com.pranit.agent.streaming.model;

/**
 * Lifecycle states for a buffered SSE agent stream.
 * Intentionally supports start/stop/cancel only (no pause/resume).
 */
public enum StreamState {
    START,
    RUNNING,
    STOP,
    CANCELED
}
