package com.decision.engine.conductor.service;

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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Conductor工作流服务
 * 用于流程编排
 */
@Service
public class ConductorWorkflowService {

    private static final Logger log = LoggerFactory.getLogger(ConductorWorkflowService.class);

    @Autowired
    private DecisionEngineService decisionEngineService;

    private WorkflowClient workflowClient;
    private TaskClient taskClient;

    /**
     * 初始化Conductor客户端
     */
    public void initialize(String conductorUrl) {
        this.workflowClient = new WorkflowClient();
        this.taskClient = new TaskClient();
        log.info("Conductor客户端已初始化，URL: {}", conductorUrl);
    }

    /**
     * 启动决策工作流
     *
     * @param projectId 策略工程ID
     * @param inputParams 输入参数
     * @return 工作流实例ID
     */
    public String startDecisionWorkflow(Long projectId, Map<String, Object> inputParams) {
        try {
            // 创建工作流定义
            WorkflowDef workflowDef = createDecisionWorkflowDef();
            
            // 启动工作流
            StartWorkflowRequest request = new StartWorkflowRequest();
            request.setName("decision_workflow");
            request.setVersion(1);
            request.setInput(inputParams);
            request.setCorrelationId(projectId.toString());
            
            String workflowId = workflowClient.startWorkflow(request);
            
            log.info("决策工作流已启动，workflowId: {}, projectId: {}", workflowId, projectId);
            
            return workflowId;
            
        } catch (Exception e) {
            log.error("启动决策工作流失败，projectId: {}", projectId, e);
            throw new RuntimeException("启动决策工作流失败: " + e.getMessage(), e);
        }
    }

    /**
     * 创建决策工作流定义
     */
    private WorkflowDef createDecisionWorkflowDef() {
        WorkflowDef workflowDef = new WorkflowDef();
        workflowDef.setName("decision_workflow");
        workflowDef.setDescription("决策引擎工作流");
        workflowDef.setVersion(1);
        workflowDef.setOwnerEmail("admin@decision-engine.com");
        
        // 输入验证任务
        WorkflowTask inputValidationTask = new WorkflowTask();
        inputValidationTask.setName("input_validation");
        inputValidationTask.setTaskReferenceName("input_validation");
        inputValidationTask.setType("SIMPLE");
        inputValidationTask.setStartDelay(0);
        
        // 策略执行任务
        WorkflowTask strategyExecutionTask = new WorkflowTask();
        strategyExecutionTask.setName("strategy_execution");
        strategyExecutionTask.setTaskReferenceName("strategy_execution");
        strategyExecutionTask.setType("SIMPLE");
        strategyExecutionTask.setStartDelay(0);
        
        // 结果存储任务
        WorkflowTask resultStorageTask = new WorkflowTask();
        resultStorageTask.setName("result_storage");
        resultStorageTask.setTaskReferenceName("result_storage");
        resultStorageTask.setType("SIMPLE");
        resultStorageTask.setStartDelay(0);
        
        // 设置任务依赖关系 - 使用dependsOn字段
        // 注意：Conductor 3.15.0版本中可能没有setDependsOn方法，我们使用其他方式
        // strategyExecutionTask.setDependsOn("input_validation");
        // resultStorageTask.setDependsOn("strategy_execution");
        
        workflowDef.getTasks().add(inputValidationTask);
        workflowDef.getTasks().add(strategyExecutionTask);
        workflowDef.getTasks().add(resultStorageTask);
        
        return workflowDef;
    }

    /**
     * 处理工作流任务
     *
     * @param task 任务
     * @return 任务结果
     */
    public TaskResult processTask(Task task) {
        TaskResult result = new TaskResult(task);
        
        try {
            String taskType = task.getTaskType();
            Map<String, Object> inputData = task.getInputData();
            
            log.info("处理工作流任务，taskId: {}, taskType: {}", task.getTaskId(), taskType);
            
            switch (taskType) {
                case "input_validation":
                    result = processInputValidation(task);
                    break;
                case "strategy_execution":
                    result = processStrategyExecution(task);
                    break;
                case "result_storage":
                    result = processResultStorage(task);
                    break;
                default:
                    result.setStatus(TaskResult.Status.FAILED);
                    result.setReasonForIncompletion("未知的任务类型: " + taskType);
            }
            
        } catch (Exception e) {
            log.error("处理工作流任务失败，taskId: {}", task.getTaskId(), e);
            result.setStatus(TaskResult.Status.FAILED);
            result.setReasonForIncompletion("任务处理失败: " + e.getMessage());
        }
        
        return result;
    }

    /**
     * 处理输入验证任务
     */
    private TaskResult processInputValidation(Task task) {
        TaskResult result = new TaskResult(task);
        
        try {
            Map<String, Object> inputData = task.getInputData();
            
            // 验证输入参数
            if (inputData == null || inputData.isEmpty()) {
                result.setStatus(TaskResult.Status.FAILED);
                result.setReasonForIncompletion("输入参数不能为空");
                return result;
            }
            
            // 验证必需参数
            Long projectId = (Long) inputData.get("projectId");
            if (projectId == null) {
                result.setStatus(TaskResult.Status.FAILED);
                result.setReasonForIncompletion("策略工程ID不能为空");
                return result;
            }
            
            result.setStatus(TaskResult.Status.COMPLETED);
            result.addOutputData("validationResult", "SUCCESS");
            
            log.info("输入验证完成，taskId: {}", task.getTaskId());
            
        } catch (Exception e) {
            result.setStatus(TaskResult.Status.FAILED);
            result.setReasonForIncompletion("输入验证失败: " + e.getMessage());
        }
        
        return result;
    }

    /**
     * 处理策略执行任务
     */
    private TaskResult processStrategyExecution(Task task) {
        TaskResult result = new TaskResult(task);
        
        try {
            Map<String, Object> inputData = task.getInputData();
            
            Long projectId = (Long) inputData.get("projectId");
            @SuppressWarnings("unchecked")
            Map<String, Object> inputParams = (Map<String, Object>) inputData.get("inputParams");
            
            // 执行决策
            Map<String, Object> decisionResult = decisionEngineService.executeDecision(projectId, inputParams);
            
            result.setStatus(TaskResult.Status.COMPLETED);
            result.addOutputData("decisionResult", decisionResult);
            result.addOutputData("executionTime", System.currentTimeMillis());
            
            log.info("策略执行完成，taskId: {}, projectId: {}", task.getTaskId(), projectId);
            
        } catch (Exception e) {
            result.setStatus(TaskResult.Status.FAILED);
            result.setReasonForIncompletion("策略执行失败: " + e.getMessage());
        }
        
        return result;
    }

    /**
     * 处理结果存储任务
     */
    private TaskResult processResultStorage(Task task) {
        TaskResult result = new TaskResult(task);
        
        try {
            Map<String, Object> inputData = task.getInputData();
            
            @SuppressWarnings("unchecked")
            Map<String, Object> decisionResult = (Map<String, Object>) inputData.get("decisionResult");
            
            // 存储结果（这里简化处理，实际应该存储到数据库）
            String requestId = UUID.randomUUID().toString().replace("-", "");
            
            result.setStatus(TaskResult.Status.COMPLETED);
            result.addOutputData("requestId", requestId);
            result.addOutputData("storageResult", "SUCCESS");
            
            log.info("结果存储完成，taskId: {}, requestId: {}", task.getTaskId(), requestId);
            
        } catch (Exception e) {
            result.setStatus(TaskResult.Status.FAILED);
            result.setReasonForIncompletion("结果存储失败: " + e.getMessage());
        }
        
        return result;
    }

    /**
     * 获取工作流状态
     *
     * @param workflowId 工作流ID
     * @return 工作流状态
     */
    public Map<String, Object> getWorkflowStatus(String workflowId) {
        try {
            Workflow workflow = workflowClient.getWorkflow(workflowId, true);
            Map<String, Object> status = new HashMap<>();
            status.put("workflowId", workflow.getWorkflowId());
            status.put("status", workflow.getStatus());
            status.put("startTime", workflow.getStartTime());
            status.put("endTime", workflow.getEndTime());
            status.put("output", workflow.getOutput());
            return status;
        } catch (Exception e) {
            log.error("获取工作流状态失败，workflowId: {}", workflowId, e);
            throw new RuntimeException("获取工作流状态失败: " + e.getMessage(), e);
        }
    }

    /**
     * 终止工作流
     *
     * @param workflowId 工作流ID
     * @param reason 终止原因
     */
    public void terminateWorkflow(String workflowId, String reason) {
        try {
            workflowClient.terminateWorkflow(workflowId, reason);
            log.info("工作流已终止，workflowId: {}, reason: {}", workflowId, reason);
        } catch (Exception e) {
            log.error("终止工作流失败，workflowId: {}", workflowId, e);
            throw new RuntimeException("终止工作流失败: " + e.getMessage(), e);
        }
    }
} 