package ca.bc.gov.restapi.results.postgres.endpoint;

import ca.bc.gov.restapi.results.common.clamav.VirusScanService;
import ca.bc.gov.restapi.results.postgres.SilvaPostgresConstants;
import ca.bc.gov.restapi.results.postgres.dto.ActivityBaseOptionsDto;
import ca.bc.gov.restapi.results.postgres.dto.ActivitySpatialUploadResponseDto;
import ca.bc.gov.restapi.results.postgres.dto.CreateActivityRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.CreateActivityResponseDto;
import ca.bc.gov.restapi.results.postgres.service.ActivityBaseOptionsService;
import ca.bc.gov.restapi.results.postgres.service.ActivitySpatialUploadService;
import ca.bc.gov.restapi.results.postgres.service.CreateActivityService;
import ca.bc.gov.restapi.results.postgres.service.CreateActivityService.SpatialUpload;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * Activity endpoints available in PostgreSQL mode. Paths are set on each method because activities
 * are created under an opening while the spatial upload and code options do not depend on one.
 */
@RestController
@RequestMapping(produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public class ActivityEndpoint {

  private final ActivitySpatialUploadService activitySpatialUploadService;
  private final VirusScanService virusScanService;
  private final CreateActivityService createActivityService;
  private final ObjectMapper objectMapper;
  private final ActivityBaseOptionsService activityBaseOptionsService;

  /**
   * Creates an activity under an opening, with an optional spatial file, or the maps of its
   * planting units for a Planting activity.
   */
  @PostMapping(
      value = "/api/openings/{openingId}/activities",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Create an activity",
      description =
          "Creates a planned or completed activity under an opening, with a basic base code or "
              + "the Planting base (PL) and its planting units. Checks run in this order: the "
              + "opening exists (404), the user has access to it (403), the optional spatial "
              + "files are read and scanned for viruses (400/422), and then the request and the "
              + "files are validated (400), including the lots of planting stock in SPAR (503 "
              + "when SPAR is unavailable). Nothing is saved when the request or a file is "
              + "invalid.")
  @ApiResponse(responseCode = "201", description = "Activity created")
  @ApiResponse(
      responseCode = "400",
      description =
          "Invalid request or spatial file, an activity or planting unit geometry is not "
              + "within the opening geometry, planting unit maps overlap, or a lot of planting "
              + "stock is not found in SPAR; every violation is listed as 'field: message'",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "403",
      description =
          "The user has no allowed role for the primary licensee client of the opening",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Opening not found",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "422",
      description = "Upload rejected by the virus scanner",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "503",
      description = "SPAR is unavailable to validate the lots of planting stock",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  public CreateActivityResponseDto createActivity(
      @PathVariable("openingId") @Parameter(description = "Opening the activity is created under")
          Long openingId,
      @RequestPart("data")
          @Parameter(
              description = "Activity creation request (JSON)",
              schema = @Schema(implementation = CreateActivityRequestDto.class))
          String rawData,
      @RequestPart(value = "file", required = false)
          @Parameter(
              description =
                  "Optional spatial file (GeoJSON or GML), up to 25MB; an empty file is ignored."
                      + " Not allowed for a Planting activity",
              schema = @Schema(type = "string", format = "binary"))
          MultipartFile file,
      @RequestPart(value = "unitFiles", required = false)
          @Parameter(
              description =
                  "Optional maps of the planting units of a Planting activity (GeoJSON or GML),"
                      + " up to 25MB each; a planting unit references its map by position with"
                      + " fileIndex, starting at 0",
              array = @ArraySchema(schema = @Schema(type = "string", format = "binary")))
          List<MultipartFile> unitFiles) {
    CreateActivityRequestDto dto;
    try {
      // Fractional numbers must be rejected, not truncated, for the whole-number fields
      dto =
          objectMapper
              .readerFor(CreateActivityRequestDto.class)
              .without(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
              .readValue(rawData);
    } catch (JsonProcessingException e) {
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Invalid JSON in 'data': " + e.getOriginalMessage());
    }
    List<SpatialUpload> unitUploads =
        unitFiles == null ? List.of() : unitFiles.stream().map(this::toUpload).toList();
    return createActivityService.createActivity(openingId, dto, toUpload(file), unitUploads);
  }

  /**
   * Wraps an uploaded file so the service reads and scans it, after the opening and access
   * checks. Browsers send an empty file part (usually with a file name) when no file was chosen,
   * which is treated as no file.
   */
  private SpatialUpload toUpload(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      return null;
    }
    return new SpatialUpload(file.getOriginalFilename(), () -> readAndScanFile(file));
  }

  /**
   * Processes an activity spatial file without creating an activity or saving geometry. The opening
   * data is returned next to the activity geometry so both can be compared.
   */
  @PostMapping(
      value = "/api/openings/{openingId}/activities/spatial/upload",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.ACCEPTED)
  @Operation(
      summary = "Upload an activity spatial file",
      description =
          "Validates and processes one Polygon or MultiPolygon feature from a GeoJSON or GML file. "
              + "Returns the geometry in EPSG:4326 and its area in hectares, with the gross area "
              + "and the geometry of the opening, without persisting data. The geometry must be "
              + "within the opening geometry (touching its boundary is allowed); the check is "
              + "skipped when the opening has no geometry.")
  @ApiResponse(responseCode = "202", description = "Processed spatial geometry and opening data")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid spatial file, or geometry not within the opening geometry",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Opening not found",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "422",
      description = "Upload rejected by the virus scanner",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  public ActivitySpatialUploadResponseDto uploadActivitySpatial(
      @PathVariable("openingId") @Parameter(description = "Opening the activity is created under")
          Long openingId,
      @RequestPart("file")
          @Parameter(
              description = "Spatial file (GeoJSON or GML), up to 25MB",
              schema = @Schema(type = "string", format = "binary"))
          MultipartFile file) {
    byte[] fileBytes = readAndScanFile(file);
    return activitySpatialUploadService.process(openingId, file.getOriginalFilename(), fileBytes);
  }

  /**
   * Processes the map of a planting unit without creating an activity or saving geometry. The
   * opening data is returned next to the unit geometry so both can be compared.
   */
  @PostMapping(
      value = "/api/openings/{openingId}/activities/units/spatial/upload",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.ACCEPTED)
  @Operation(
      summary = "Upload a planting unit spatial file",
      description =
          "Validates and processes the map of one planting unit of a Planting activity, with the "
              + "same rules as the activity spatial file: one Polygon or MultiPolygon feature "
              + "from a GeoJSON or GML file, within the opening geometry (touching its boundary "
              + "is allowed; the check is skipped when the opening has no geometry). Returns the "
              + "geometry in EPSG:4326 and its area in hectares, with the geometry of the "
              + "opening, without persisting data. Overlaps with the other planting units are "
              + "checked when the activity is created.")
  @ApiResponse(responseCode = "202", description = "Processed spatial geometry and opening data")
  @ApiResponse(
      responseCode = "400",
      description = "Invalid spatial file, or geometry not within the opening geometry",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "404",
      description = "Opening not found",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  @ApiResponse(
      responseCode = "422",
      description = "Upload rejected by the virus scanner",
      content = @Content(schema = @Schema(implementation = ProblemDetail.class)))
  public ActivitySpatialUploadResponseDto uploadUnitSpatial(
      @PathVariable("openingId") @Parameter(description = "Opening the activity is created under")
          Long openingId,
      @RequestPart("file")
          @Parameter(
              description = "Spatial file (GeoJSON or GML), up to 25MB",
              schema = @Schema(type = "string", format = "binary"))
          MultipartFile file) {
    byte[] fileBytes = readAndScanFile(file);
    return activitySpatialUploadService.processPlantingUnit(
        openingId, file.getOriginalFilename(), fileBytes);
  }

  /** Lists the codes that can be used with an activity base. */
  @GetMapping("/api/codes/silv-base/{baseCode}/activity-options")
  @Operation(
      summary = "Get activity options for a base",
      description =
          "Lists the technique and method combinations, objectives and funding sources that can "
              + "be used with the base. Only codes currently in effect are returned. An unknown "
              + "base returns empty lists.")
  public ActivityBaseOptionsDto getActivityOptions(
      @Parameter(description = "Activity base code", example = "SP") @PathVariable
          String baseCode) {
    return activityBaseOptionsService.getOptions(baseCode);
  }

  /**
   * Checks that the uploaded file is present and within the size limit, reads it and scans it for
   * viruses before anything else is done with it.
   */
  private byte[] readAndScanFile(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploaded file is null or empty");
    }
    if (file.getSize() > SilvaPostgresConstants.MAX_SPATIAL_FILE_SIZE_BYTES) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "File exceeds 25MB size limit");
    }
    byte[] fileBytes;
    try {
      fileBytes = file.getBytes();
    } catch (IOException e) {
      throw new ResponseStatusException(
          HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read file: " + e.getMessage(), e);
    }
    virusScanService.scanOrThrow(fileBytes, file.getOriginalFilename());
    return fileBytes;
  }
}
