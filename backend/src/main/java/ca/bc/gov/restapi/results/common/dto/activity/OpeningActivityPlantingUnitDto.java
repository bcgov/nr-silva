package ca.bc.gov.restapi.results.common.dto.activity;

import java.math.BigDecimal;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A planting unit of a Planting activity, grouping its stock with its area values. */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OpeningActivityPlantingUnitDto {

  private Long plantingUnitId;
  private Integer unitSeqNo;
  private BigDecimal plantedArea;
  private BigDecimal featureArea;
  private Long totalPlanting;
  private List<OpeningActivitySpeciesDetailsDto> stocks;
}
