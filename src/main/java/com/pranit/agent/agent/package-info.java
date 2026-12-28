@org.springframework.modulith.ApplicationModule(
        displayName = "Agent",
        allowedDependencies = {"shared", "datasource::model", "guardrail::api"}
)
package com.pranit.agent.agent;
