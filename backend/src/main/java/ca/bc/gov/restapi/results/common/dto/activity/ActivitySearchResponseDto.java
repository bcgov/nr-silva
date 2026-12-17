package ca.bc.gov.restapi.results.common.dto.activity;

import ca.bc.gov.restapi.results.common.dto.CodeDescriptionDto;
import ca.bc.gov.restapi.results.common.dto.ForestClientDto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.With;

@With
public record ActivitySearchResponseDto(
    Long activityId,
    CodeDescriptionDto base,
    CodeDescriptionDto technique,
    CodeDescriptionDto method,
    boolean isComplete,
    CodeDescriptionDto fundingSource,
    String fileId,
    String cutBlock,
    Long openingId,
    String cuttingPermit,
    BigDecimal treatmentAmountArea,
    String intraAgencyNumber,
    CodeDescriptionDto openingCategory,
    CodeDescriptionDto orgUnit,
    ForestClientDto openingClient,
    LocalDateTime updateTimestamp,
    @Schema(
            requiredMode = Schema.RequiredMode.REQUIRED,
            description = "All funding sources of the activity. fundingSource repeats the first one.")
        List<CodeDescriptionDto> fundingSources) {}
