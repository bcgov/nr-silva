package ca.bc.gov.restapi.results.common.dto.activity;

import ca.bc.gov.restapi.results.common.dto.CodeDescriptionDto;
import java.util.List;
import java.util.Objects;
import lombok.Data;
import lombok.EqualsAndHashCode;

@EqualsAndHashCode(callSuper = true)
@Data
public class OpeningActivitySpeciesDto extends OpeningActivityBaseDto {

  private List<OpeningActivitySpeciesDetailsDto> species;
  private List<OpeningActivityPlantingUnitDto> plantingUnits;

  public OpeningActivitySpeciesDto(OpeningActivityBaseDto base) {
    super(base);
  }

  public long getTotalSpecies() {
    if (species == null) {
      return 0L;
    }
    return species.stream()
        .map(OpeningActivitySpeciesDetailsDto::species)
        .filter(Objects::nonNull)
        .map(CodeDescriptionDto::code)
        .filter(Objects::nonNull)
        .distinct()
        .count();
  }
}
