package com.decision.engine.conductor.service;

import com.decision.engine.core.domain.DecisionCommand;
import com.decision.engine.core.domain.DecisionOutcome;
import com.decision.engine.core.domain.DecisionStatus;
import com.decision.engine.core.domain.EnvironmentNames;
import com.decision.engine.core.service.DecisionEngineService;
import com.netflix.conductor.client.http.TaskClient;
import com.netflix.conductor.client.http.WorkflowClient;
import com.netflix.conductor.common.metadata.tasks.Task;
import com.netflix.conductor.common.metadata.tasks.TaskResult;
import com.netflix.conductor.common.metadata.workflow.StartWorkflowRequest;
import com.netflix.conductor.common.metadata.workflow.WorkflowDef;
import com.netflix.conductor.common.metadata.workflow.WorkflowTask;
import com.netflix.conductor.common.run.Workflow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Conductor workflow integration.
 *
 * <p>The Conductor clients must be initialised with {@link #initialize(String)} (or by the host
 * application providing configured clients). The workflow definition produced by
 * {@link #createDecisionWorkflowDef()} has to be registered with Conductor before starting it;
 * tasks in a Conductor definition execute sequentially by default.</p>
 */
@Service
public class ConductorWorkflowService {

    public static final String WORKFLOW_NAME = "decision_workflow";
    public static final int WORKFLOW_VERSION = 1;

    private static final Logger log = LoggerFactory.getLogger(ConductorWorkflowService.class);

    private final DecisionEngineService decisionEngineService;

    private volatile WorkflowClient workflowClient;
    private volatile TaskClient taskClient;

    public ConductorWorkflowService(DecisionEngineService decisionEngineService) {
        this.decisionEngineService = decisionEngineService;
    }

    /**
     * Creates and configures the Conductor clients. Before this fix the URL was logged but
     * never applied to the clients, so every call targeted the Conductor default URL.
     */
    public synchronized void initialize(String conductorUrl) {
        if (conductorUrl == null || conductorUrl.isBlank()) {
            throw new IllegalArgumentException("conductorUrl must not be blank");
        }
        String baseUrl = conductorUrl.endsWith("/")
                ? conductorUrl.substring(0, conductorUrl.length() - 1)
                : conductorUrl;
        WorkflowClient workflow = new WorkflowClient();
        workflow.setRootURI(baseUrl);
        TaskClient task = new TaskClient();
        task.setRootURI(baseUrl);
        this.workflowClient = workflow;
        this.taskClient = task;
        log.info("Conductor clients initialised, url={}", baseUrl);
    }

    public boolean isInitialized() {
        return workflowClient != null && taskClient != null;
    }

    /**
     * Starts the decision workflow. The workflow input carries projectId, requestId and
     * environment so that tasks can execute deterministically.
     */
    public String startDecisionWorkflow(Long projectId, Map<String, Object> inputParams) {
        WorkflowClient client = requireWorkflowClient();
        if (projectId == null || projectId <= 0) {
            throw new IllegalArgumentException("projectId must be positive");
        }
        try {
            Map<String, Object> workflowInput = new LinkedHashMap<>();
            if (inputParams != null) {
                workflowInput.putAll(inputParams);
            }
            workflowInput.put("projectId", projectId);
            workflowInput.put("requestId", UUID.randomUUID().toString().replace("-", ""));
            StartWorkflowRequest request = new StartWorkflowRequest();
            request.setName(WORKFLOW_NAME);
            request.setVersion(WORKFLOW_VERSION);
            request.setInput(workflowInput);
            request.setCorrelationId(projectId.toString());
            String workflowId = client.startWorkflow(request);
            log.info("Decision workflow started, workflowId={}, projectId={}", workflowId, projectId);
            return workflowId;
        } catch (RuntimeException e) {
            log.error("Failed to start decision workflow, projectId={}", projectId, e);
            throw new IllegalStateException("failed to start decision workflow: " + e.getMessage(), e);
        }
    }

    /**
     * Workflow definition: input validation → strategy execution → result pass-through.
     * Tasks are executed sequentially in list order by Conductor.
     */
    public WorkflowDef createDecisionWorkflowDef() {
        WorkflowDef definition = new WorkflowDef();
        definition.setName(WORKFLOW_NAME);
        definition.setDescription("Decision engine workflow");
        definition.setVersion(WORKFLOW_VERSION);
        definition.setOwnerEmail("admin@decision-engine.com");

        definition.getTasks().add(simpleTask("input_validation"));
        definition.getTasks().add(simpleTask("strategy_execution"));
        definition.getTasks().add(simpleTask("result_storage"));
        return definition;
    }

    private WorkflowTask simpleTask(String name) {
        WorkflowTask task = new WorkflowTask();
        task.setName(name);
        task.setTaskReferenceName(name);
        task.setType("SIMPLE");
        return task;
    }

    /**
     * Handles a Conductor task callback.
     */
    public TaskResult processTask(Task task) {
        TaskResult result = new TaskResult(task);
        try {
            String taskName = task.getTaskDefName() != null
                    ? task.getTaskDefName()
                    : task.getTaskType();
            log.info("Processing Conductor task, taskId={}, taskName={}", task.getTaskId(), taskName);
            switch (taskName) {
                case "input_validation":
                    return processInputValidation(task);
                case "strategy_execution":
                    return processStrategyExecution(task);
                case "result_storage":
                    return processResultStorage(task);
                default:
                    result.setStatus(TaskResult.Status.FAILED);
                    result.setReasonForIncompletion("unknown task: " + taskName);
                    return result;
            }
        } catch (RuntimeException e) {
            log.error("Failed to process Conductor task, taskId={}", task.getTaskId(), e);
            result.setStatus(TaskResult.Status.FAILED);
            result.setReasonForIncompletion("task processing failed: " + e.getMessage());
            return result;
        }
    }

    private TaskResult processInputValidation(Task task) {
        TaskResult result = new TaskResult(task);
        Map<String, Object> inputData = task.getInputData();
        if (inputData == null || inputData.isEmpty()) {
            result.setStatus(TaskResult.Status.FAILED);
            result.setReasonForIncompletion("workflow input must not be empty");
            return result;
        }
        Long projectId = toLong(inputData.get("projectId"));
        if (projectId == null || projectId <= 0) {
            result.setStatus(TaskResult.Status.FAILED);
            result.setReasonForIncompletion("projectId must be a positive number");
            return result;
        }
        result.setStatus(TaskResult.Status.COMPLETED);
        result.addOutputData("validationResult", "SUCCESS");
        return result;
    }

    @SuppressWarnings("unchecked")
    private TaskResult processStrategyExecution(Task task) {
        TaskResult result = new TaskResult(task);
        Map<String, Object> inputData = task.getInputData();
        Long projectId = toLong(inputData.get("projectId"));
        if (projectId == null) {
            result.setStatus(TaskResult.Status.FAILED);
            result.setReasonForIncompletion("projectId must be a positive number");
            return result;
        }
        Object rawInput = inputData.get("inputParams");
        Map<String, Object> inputParams = rawInput instanceof Map<?, ?> map
                ? (Map<String, Object>) map
                : Map.of();
        String requestId = inputData.get("requestId") instanceof String id && !id.isBlank()
                ? id
                : UUID.randomUUID().toString().replace("-", "");
        String environment = EnvironmentNames.normalize(
                inputData.get("environment") instanceof String env ? env : null);
        DecisionOutcome outcome = decisionEngineService.execute(new DecisionCommand(
                requestId, projectId, environment, inputParams, null, null, null));
        result.addOutputData("requestId", outcome.requestId());
        result.addOutputData("strategyVersion", outcome.strategyVersion());
        if (outcome.status() == DecisionStatus.SUCCESS) {
            result.addOutputData("decisionResult", outcome.result());
            result.setStatus(TaskResult.Status.COMPLETED);
        } else {
            result.addOutputData("errorCode", outcome.errorCode() == null
                    ? null : outcome.errorCode().name());
            result.setStatus(TaskResult.Status.FAILED);
            result.setReasonForIncompletion(outcome.errorMessage());
        }
        return result;
    }

    private TaskResult processResultStorage(Task task) {
        TaskResult result = new TaskResult(task);
        Map<String, Object> inputData = task.getInputData();
        result.addOutputData("requestId", inputData.get("requestId"));
        result.addOutputData("storageResult", "SUCCESS");
        result.setStatus(TaskResult.Status.COMPLETED);
        return result;
    }

    public Map<String, Object> getWorkflowStatus(String workflowId) {
        Workflow workflow = requireWorkflowClient().getWorkflow(workflowId, true);
        Map<String, Object> status = new HashMap<>();
        status.put("workflowId", workflow.getWorkflowId());
        status.put("status", workflow.getStatus());
        status.put("startTime", workflow.getStartTime());
        status.put("endTime", workflow.getEndTime());
        status.put("output", workflow.getOutput());
        return status;
    }

    public void terminateWorkflow(String workflowId, String reason) {
        requireWorkflowClient().terminateWorkflow(workflowId, reason);
        log.info("Workflow terminated, workflowId={}, reason={}", workflowId, reason);
    }

    private WorkflowClient requireWorkflowClient() {
        WorkflowClient client = workflowClient;
        if (client == null) {
            throw new IllegalStateException("ConductorWorkflowService is not initialized; call initialize(url) first");
        }
        return client;
    }

    private static Long toLong(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
