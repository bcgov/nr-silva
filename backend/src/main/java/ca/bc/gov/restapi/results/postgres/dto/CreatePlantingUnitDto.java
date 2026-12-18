package ca.bc.gov.restapi.results.postgres.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.List;

/**
 * A planting unit of a Planting activity. Units are numbered by their position in the request.
 *
 * @param plantedArea the planted area of the unit in hectares
 * @param fileIndex optional position of the unit map in the {@code unitFiles} parts of the request,
 *     starting at 0; null when the unit has no map
 * @param stocks the planting stock of the unit
 */
public record CreatePlantingUnitDto(
    @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 10, fraction = 1)
        BigDecimal plantedArea,
    @PositiveOrZero Integer fileIndex,
    List<@NotNull @Valid CreatePlantingStockDto> stocks) {}
