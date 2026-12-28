@org.springframework.modulith.ApplicationModule(
        displayName = "Workflow",
        allowedDependencies = {"shared", "datasource::api", "datasource::model", "agent::model", "hitl::api", "hitl::model", "hitl::exception"}
)
package com.pranit.agent.workflow;
