package ca.bc.gov.restapi.results.postgres.dto;

import ca.bc.gov.restapi.results.common.dto.CodeDescriptionDto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/**
 * Codes currently in effect that can be used with an activity base.
 *
 * @param techniqueMethods valid technique and method combinations
 * @param objectives objectives allowed for the base
 * @param fundingSources funding sources allowed for the base
 */
public record ActivityBaseOptionsDto(
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        List<ActivityTechniqueMethodDto> techniqueMethods,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<CodeDescriptionDto> objectives,
    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        List<CodeDescriptionDto> fundingSources) {}
