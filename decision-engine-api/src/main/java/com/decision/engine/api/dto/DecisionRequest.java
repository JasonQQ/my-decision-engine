package com.decision.engine.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.Map;

/**
 * 决策请求DTO
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DecisionRequest {

    @NotBlank(message = "requestId must not be blank")
    @Size(max = 128, message = "requestId must be at most 128 characters")
    @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_.:\\-]{0,127}",
            message = "requestId has an invalid format")
    private String requestId;

    @NotNull(message = "inputParams must not be null")
    @Size(max = 500, message = "inputParams must not contain more than 500 entries")
    private Map<String, Object> inputParams;

    @Size(max = 64, message = "userId must be at most 64 characters")
    private String userId;

    @Size(max = 64, message = "businessId must be at most 64 characters")
    private String businessId;

    @Size(max = 64, message = "clientIp must be at most 64 characters")
    private String clientIp;

    @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,31}",
            message = "environment has an invalid format")
    private String environment;
}
