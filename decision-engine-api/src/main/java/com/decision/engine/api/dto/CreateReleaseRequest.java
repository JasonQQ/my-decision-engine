package com.decision.engine.api.dto;

import com.decision.engine.core.domain.InputVariable;
import com.decision.engine.core.domain.StrategyRule;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.util.List;

/**
 * Request body for creating (and validating) a strategy release.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateReleaseRequest {

    @NotBlank(message = "version must not be blank")
    @Size(max = 64, message = "version must be at most 64 characters")
    @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9._-]{0,63}", message = "version has an invalid format")
    private String version;

    @Size(max = 200, message = "name must be at most 200 characters")
    private String name;

    @Size(max = 1000, message = "description must be at most 1000 characters")
    private String description;

    @NotNull(message = "rules must not be null")
    @Size(max = 200, message = "rules must not contain more than 200 entries")
    private List<StrategyRule> rules;

    @Size(max = 500, message = "inputVariables must not contain more than 500 entries")
    private List<InputVariable> inputVariables;

    @NotBlank(message = "createdBy must not be blank")
    @Size(max = 100, message = "createdBy must be at most 100 characters")
    private String createdBy;
}
