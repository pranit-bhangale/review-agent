@org.springframework.modulith.ApplicationModule(
        displayName = "API",
        allowedDependencies = {"shared", "datasource::api", "datasource::model", "agent::model", "hitl::model", "guardrail::api", "session::api", "session::model", "rag::api", "rag::model", "workflow::api", "streaming::api", "streaming::model"}
)
package com.pranit.agent.api;
