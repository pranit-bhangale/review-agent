package com.pranit.agent.streaming.api;

import com.pranit.agent.streaming.model.StreamState;

/**
 * Control handle for a buffered SSE stream with strictly 4 states:
 * {@link StreamState#START}, {@link StreamState#RUNNING},
 * {@link StreamState#STOP}, and {@link StreamState#CANCELED}.
 */
public interface StreamHandle {

    String streamId();

    StreamState state();

    boolean start();

    boolean stop();

    boolean cancel();
}
