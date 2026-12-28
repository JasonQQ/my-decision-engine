package com.decision.engine.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/**
 * Request body for activating a strategy release in an environment.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeploymentRequest {

    @NotBlank(message = "releaseId must not be blank")
    @Size(max = 64, message = "releaseId must be at most 64 characters")
    private String releaseId;

    @NotBlank(message = "environment must not be blank")
    @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,31}", message = "environment has an invalid format")
    private String environment;

    @NotBlank(message = "actor must not be blank")
    @Size(max = 100, message = "actor must be at most 100 characters")
    private String actor;
}
