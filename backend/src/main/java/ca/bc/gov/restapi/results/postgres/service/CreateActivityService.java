package ca.bc.gov.restapi.results.postgres.service;

import ca.bc.gov.restapi.results.common.enums.SparLotType;
import ca.bc.gov.restapi.results.common.exception.NotFoundGenericException;
import ca.bc.gov.restapi.results.common.security.LoggedUserHelper;
import ca.bc.gov.restapi.results.common.util.DateUtil;
import ca.bc.gov.restapi.results.postgres.dto.CreateActivityRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.CreateActivityResponseDto;
import ca.bc.gov.restapi.results.postgres.dto.CreatePlantingStockDto;
import ca.bc.gov.restapi.results.postgres.dto.CreatePlantingUnitDto;
import ca.bc.gov.restapi.results.postgres.entity.CutBlockOpenAdminEntity;
import ca.bc.gov.restapi.results.postgres.entity.activity.ActivityTreatmentUnitEntity;
import ca.bc.gov.restapi.results.postgres.entity.activity.ActivityTuCommentLinkEntity;
import ca.bc.gov.restapi.results.postgres.entity.activity.ActivityTuFundSrceEntity;
import ca.bc.gov.restapi.results.postgres.entity.activity.ActivityTuObjectiveEntity;
import ca.bc.gov.restapi.results.postgres.entity.activity.PlantingRsltEntity;
import ca.bc.gov.restapi.results.postgres.entity.activity.PlantingUnitEntity;
import ca.bc.gov.restapi.results.postgres.entity.comment.SilvicultureCommentEntity;
import ca.bc.gov.restapi.results.postgres.entity.opening.OpeningEntity;
import ca.bc.gov.restapi.results.postgres.enums.ActivityStatus;
import ca.bc.gov.restapi.results.postgres.repository.ActivityTreatmentUnitPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.ActivityTuCommentLinkPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.ActivityTuFundSrcePostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.ActivityTuObjectivePostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.CutBlockOpenAdminPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.OpeningPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.PlantingRsltPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.PlantingUnitPostgresRepository;
import ca.bc.gov.restapi.results.postgres.repository.SilvicultureCommentPostgresRepository;
import ca.bc.gov.restapi.results.postgres.security.OperationAccessPolicy;
import ca.bc.gov.restapi.results.postgres.security.ProtectedOperation;
import ca.bc.gov.restapi.results.postgres.service.ActivityGeometryService.ProcessedGeometry;
import ca.bc.gov.restapi.results.postgres.service.PlantingLotService.ResolvedLot;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Creates an activity under an opening: a basic activity, or a Planting activity with its planting
 * units and stocks.
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "server", name = "primary-db", havingValue = "postgres")
public class CreateActivityService {

  // results_ind: 'N' is the planned set of values, 'Y' the actual set
  private static final String PLANNED_SET = "N";
  private static final String ACTUAL_SET = "Y";
  private static final String HECTARES = "HA";
  private static final String COMMENT_SOURCE_CODE = "RSLT";
  private static final String COMMENT_TYPE_CODE = "GENERAL";

  private final CreateActivityValidationService validationService;
  private final PlantingValidationService plantingValidationService;
  private final ActivityGeometryService geometryService;
  private final ActivityTreatmentUnitPostgresRepository activityRepository;
  private final ActivityTuObjectivePostgresRepository objectiveRepository;
  private final ActivityTuFundSrcePostgresRepository fundSrceRepository;
  private final SilvicultureCommentPostgresRepository commentRepository;
  private final ActivityTuCommentLinkPostgresRepository commentLinkRepository;
  private final PlantingUnitPostgresRepository plantingUnitRepository;
  private final PlantingRsltPostgresRepository plantingRsltRepository;
  private final OpeningPostgresRepository openingRepository;
  private final CutBlockOpenAdminPostgresRepository cboaRepository;
  private final OperationAccessPolicy accessPolicy;
  private final LoggedUserHelper loggedUserHelper;

  /**
   * A spatial file uploaded with the request.
   *
   * @param fileName the original name of the file
   * @param reader reads the file, checks its size and scans it for viruses. It is only called once
   *     the opening is known to exist and the user has access to it, and before the request is
   *     validated or anything is saved.
   */
  public record SpatialUpload(String fileName, Supplier<byte[]> reader) {}

  // Compares the file content, not the array reference
  private record UploadedFile(String fileName, byte[] bytes) {

    @Override
    public boolean equals(Object other) {
      return other instanceof UploadedFile file
          && Objects.equals(fileName, file.fileName)
          && Arrays.equals(bytes, file.bytes);
    }

    @Override
    public int hashCode() {
      return 31 * Objects.hashCode(fileName) + Arrays.hashCode(bytes);
    }

    @Override
    public String toString() {
      return "UploadedFile[fileName=" + fileName + ", size=" + bytes.length + "]";
    }
  }

  // The activity the planting units and stocks are saved under, with the audit values
  private record PlantingTarget(
      Long activityId, String resultsInd, String userId, LocalDateTime now) {}

  /**
   * Validates and creates the activity with its objectives, funding sources and comment.
   *
   * @param openingId the opening the activity is created under
   * @param dto the request
   * @return the created activity
   */
  @Transactional
  public CreateActivityResponseDto createActivity(Long openingId, CreateActivityRequestDto dto) {
    return create(openingId, dto, null, List.of());
  }

  /**
   * Validates and creates the activity with its objectives, funding sources, comment and the
   * optional spatial file. Nothing is saved when the request or the file is invalid.
   *
   * @param openingId the opening the activity is created under
   * @param dto the request
   * @param fileName the original name of the spatial file, or null when there is no file
   * @param fileReader reads the spatial file, or null when there is no file; see {@link
   *     SpatialUpload#reader()}
   * @return the created activity
   */
  @Transactional
  public CreateActivityResponseDto createActivity(
      Long openingId, CreateActivityRequestDto dto, String fileName, Supplier<byte[]> fileReader) {
    return create(
        openingId,
        dto,
        fileReader == null ? null : new SpatialUpload(fileName, fileReader),
        List.of());
  }

  /**
   * Validates and creates the activity with its objectives, funding sources, comment, planting
   * units and stocks, and spatial files. Nothing is saved when the request or a file is invalid.
   *
   * @param openingId the opening the activity is created under
   * @param dto the request
   * @param activityFile the activity spatial file, or null when there is none; not allowed for a
   *     Planting activity
   * @param unitFiles the planting unit maps, referenced by position from the planting units; an
   *     entry is null when its part was empty
   * @return the created activity
   */
  @Transactional
  public CreateActivityResponseDto createActivity(
      Long openingId,
      CreateActivityRequestDto dto,
      SpatialUpload activityFile,
      List<SpatialUpload> unitFiles) {
    return create(openingId, dto, activityFile, unitFiles);
  }

  // Shared by the transactional entry points so one does not call another through 'this'
  private CreateActivityResponseDto create(
      Long openingId,
      CreateActivityRequestDto dto,
      SpatialUpload activityFile,
      List<SpatialUpload> unitFiles) {
    // 404 for an unknown opening first, then 403, then the files are read and scanned; only then
    // the opening row is locked and the request validated, so users without access can neither
    // make the server process a file nor hold the lock
    if (!openingRepository.existsById(openingId)) {
      throw new NotFoundGenericException("Opening");
    }
    accessPolicy.requireOpeningRole(ProtectedOperation.CREATE_ACTIVITY, openingId);
    UploadedFile activityUpload = read(activityFile);
    SortedMap<Integer, UploadedFile> unitUploads = new TreeMap<>();
    for (int fileIndex = 0; fileIndex < unitFiles.size(); fileIndex++) {
      if (unitFiles.get(fileIndex) != null) {
        unitUploads.put(fileIndex, read(unitFiles.get(fileIndex)));
      }
    }
    // The lock serialises creates under the same opening: the activity sequence number is
    // MAX + 1 and the opening revision count is read-modify-write, both would race otherwise
    OpeningEntity opening =
        openingRepository
            .findByIdForUpdate(openingId)
            .orElseThrow(() -> new NotFoundGenericException("Opening"));
    validationService.validate(
        dto, openingGrossArea(opening), activityUpload != null, unitUploads.keySet());
    // Resolved before any file is processed, so invalid lots are reported first
    final List<List<ResolvedLot>> lots =
        isPlanting(dto) ? plantingValidationService.resolveLots(dto) : List.of();
    SortedMap<Integer, ProcessedGeometry> unitGeometries =
        processUnitFiles(openingId, plantingUnitsOf(dto), unitUploads);
    ProcessedGeometry geometry = null;
    if (activityUpload != null) {
      geometry =
          geometryService.process(
              openingId,
              activityUpload.fileName(),
              activityUpload.bytes(),
              ActivityGeometryService.ACTIVITY_SUBJECT);
    } else if (!unitGeometries.isEmpty()) {
      geometry = geometryService.combinePlantingUnits(unitGeometries);
    }
    String userId = loggedUserHelper.getAuditUserId();
    LocalDateTime now = DateUtil.nowInVancouver();
    String resultsInd = dto.status() == ActivityStatus.COMPLETED ? ACTUAL_SET : PLANNED_SET;

    Long activityId = activityRepository.nextActivityId();
    activityRepository.save(buildActivity(dto, opening, activityId, resultsInd, userId, now));
    if (geometry != null) {
      geometryService.save(activityId, geometry, userId, now);
    }
    savePlanting(
        plantingUnitsOf(dto),
        lots,
        unitGeometries,
        new PlantingTarget(activityId, resultsInd, userId, now));
    saveObjectives(dto.objectiveCodes(), activityId, resultsInd, userId, now);
    saveFundingSources(dto.fundingSourceCodes(), activityId, resultsInd, userId, now);
    saveComment(dto.comment(), activityId, userId, now);
    touchOpening(opening, userId, now);

    return new CreateActivityResponseDto(activityId, opening.getId(), dto.status(), dto.baseCode());
  }

  private UploadedFile read(SpatialUpload upload) {
    return upload == null ? null : new UploadedFile(upload.fileName(), upload.reader().get());
  }

  private SortedMap<Integer, ProcessedGeometry> processUnitFiles(
      Long openingId,
      List<CreatePlantingUnitDto> units,
      SortedMap<Integer, UploadedFile> unitUploads) {
    SortedMap<Integer, ProcessedGeometry> geometries = new TreeMap<>();
    for (int unitIndex = 0; unitIndex < units.size(); unitIndex++) {
      Integer fileIndex = units.get(unitIndex).fileIndex();
      if (fileIndex != null) {
        UploadedFile upload = unitUploads.get(fileIndex);
        geometries.put(unitIndex, processUnitFile(openingId, unitIndex, upload));
      }
    }
    return geometries;
  }

  // The file errors of a unit are reported against the unit
  private ProcessedGeometry processUnitFile(Long openingId, int unitIndex, UploadedFile upload) {
    try {
      return geometryService.process(
          openingId,
          upload.fileName(),
          upload.bytes(),
          ActivityGeometryService.PLANTING_UNIT_SUBJECT);
    } catch (ResponseStatusException e) {
      if (e.getStatusCode().value() != HttpStatus.BAD_REQUEST.value()) {
        throw e;
      }
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "plantingUnits[" + unitIndex + "]: " + e.getReason(), e);
    }
  }

  private void savePlanting(
      List<CreatePlantingUnitDto> units,
      List<List<ResolvedLot>> lots,
      SortedMap<Integer, ProcessedGeometry> unitGeometries,
      PlantingTarget target) {
    if (units.isEmpty()) {
      return;
    }
    // Units get their id from an identity column, so they are inserted right away and the
    // activity they reference must be inserted first
    activityRepository.flush();
    List<PlantingRsltEntity> stocks = new ArrayList<>();
    for (int unitIndex = 0; unitIndex < units.size(); unitIndex++) {
      CreatePlantingUnitDto unit = units.get(unitIndex);
      ProcessedGeometry geometry = unitGeometries.get(unitIndex);
      PlantingUnitEntity saved =
          plantingUnitRepository.save(
              PlantingUnitEntity.builder()
                  .activityTreatmentUnitId(target.activityId())
                  .resultsInd(target.resultsInd())
                  .unitSeqNo(unitIndex + 1)
                  .plantedArea(unit.plantedArea())
                  .geometry(geometry == null ? null : geometry.geometry())
                  .featureArea(geometry == null ? null : geometry.area())
                  .featurePerimeter(geometry == null ? null : geometry.perimeter())
                  .entryUserId(target.userId())
                  .entryTimestamp(target.now())
                  .updateUserId(target.userId())
                  .updateTimestamp(target.now())
                  .revisionCount(1)
                  .build());
      List<CreatePlantingStockDto> unitStocks = stocksOf(unit);
      for (int stockIndex = 0; stockIndex < unitStocks.size(); stockIndex++) {
        stocks.add(
            buildStock(
                unitStocks.get(stockIndex),
                lots.get(unitIndex).get(stockIndex),
                stocks.size() + 1,
                saved.getId(),
                target));
      }
    }
    plantingRsltRepository.saveAll(stocks);
  }

  // The sequence number runs across all units of the activity, as it is part of the key
  private PlantingRsltEntity buildStock(
      CreatePlantingStockDto stock,
      ResolvedLot lot,
      int sequenceNumber,
      Long plantingUnitId,
      PlantingTarget target) {
    boolean vegLot = lot.lotType() == SparLotType.VEG_LOT;
    return PlantingRsltEntity.builder()
        .activityTreatmentUnitId(target.activityId())
        .resultsInd(target.resultsInd())
        .plantRsltSeqNo(sequenceNumber)
        .plantingUnitId(plantingUnitId)
        .silvTreeSpeciesCode(lot.speciesCode())
        .numberPlanted(stock.numberPlanted())
        .plantedNoBeyondXferLimit(stock.numberBeyondTransferLimit())
        .seedlotNumber(vegLot ? null : lot.lotNumber())
        .vegLotId(vegLot ? lot.lotNumber() : null)
        .requestSkey(lot.requestSkey())
        .itemId(lot.itemId())
        .entryUserId(target.userId())
        .entryTimestamp(target.now())
        .updateUserId(target.userId())
        .updateTimestamp(target.now())
        .revisionCount(1)
        .build();
  }

  private boolean isPlanting(CreateActivityRequestDto dto) {
    return PlantingValidationService.PLANTING_BASE_CODE.equals(dto.baseCode());
  }

  private List<CreatePlantingUnitDto> plantingUnitsOf(CreateActivityRequestDto dto) {
    return isPlanting(dto) && dto.plantingUnits() != null ? dto.plantingUnits() : List.of();
  }

  private List<CreatePlantingStockDto> stocksOf(CreatePlantingUnitDto unit) {
    return unit.stocks() == null ? List.of() : unit.stocks();
  }

  // Total number of trees planted by a Planting activity, null when it has no planting stock
  private Long totalPlanted(CreateActivityRequestDto dto) {
    List<Long> planted =
        plantingUnitsOf(dto).stream()
            .flatMap(unit -> stocksOf(unit).stream())
            .map(CreatePlantingStockDto::numberPlanted)
            .toList();
    return planted.isEmpty() ? null : planted.stream().mapToLong(Long::longValue).sum();
  }

  // Same resolution as the opening details: the opening's own value, else the prime cut block's
  private BigDecimal openingGrossArea(OpeningEntity opening) {
    if (opening.getOpeningGrossArea() != null) {
      return opening.getOpeningGrossArea();
    }
    return cboaRepository
        .findFirstByOpeningIdAndOpeningPrimeLicenceInd(opening.getId(), "Y")
        .map(CutBlockOpenAdminEntity::getOpeningGrossArea)
        .orElse(null);
  }

  private ActivityTreatmentUnitEntity buildActivity(
      CreateActivityRequestDto dto,
      OpeningEntity opening,
      Long activityId,
      String resultsInd,
      String userId,
      LocalDateTime now) {
    var activity =
        ActivityTreatmentUnitEntity.builder()
            .id(activityId)
            .isNew(true)
            .activityTuSeqNo(activityRepository.nextSequenceNumber(opening.getId()))
            .orgUnitNo(opening.getOrgUnitNo())
            .openingId(opening.getId())
            .silvBaseCode(dto.baseCode())
            .silvActivityMeasurementCode(HECTARES)
            .activityLicenseeId(dto.licenseeActivityId())
            .fiaProjectId(dto.projectNumber())
            .plannedDate(dto.plannedDate() == null ? null : dto.plannedDate().atStartOfDay())
            .plannedTreatmentAmount(dto.plannedArea())
            .plannedTreatmentCost(toWholeDollars(dto.plannedCost()))
            .actPlantedNo(totalPlanted(dto))
            .resultsInd(resultsInd)
            .entryUserid(userId)
            .entryTimestamp(now)
            .updateUserid(userId)
            .updateTimestamp(now)
            .revisionCount(1);

    if (dto.status() == ActivityStatus.COMPLETED) {
      activity
          .silvTechniqueCode(dto.techniqueCode())
          .silvMethodCode(dto.methodCode())
          .treatmentAmount(dto.treatedArea())
          .actualTreatmentCost(toWholeDollars(dto.actualCost()))
          .atuCompletionDate(dto.completionDate().atStartOfDay());
    } else {
      activity.planSilvTechniqueCode(dto.techniqueCode()).planSilvMethodCode(dto.methodCode());
    }
    return activity.build();
  }

  private void saveObjectives(
      List<String> codes, Long activityId, String resultsInd, String userId, LocalDateTime now) {
    if (codes == null) {
      return;
    }
    objectiveRepository.saveAll(
        IntStream.range(0, codes.size())
            .mapToObj(
                index ->
                    ActivityTuObjectiveEntity.builder()
                        .activityTreatmentUnitId(activityId)
                        .resultsInd(resultsInd)
                        .silvObjectiveCode(codes.get(index))
                        .objectiveOrder((short) (index + 1))
                        .entryUserid(userId)
                        .entryTimestamp(now)
                        .build())
            .toList());
  }

  private void saveFundingSources(
      List<String> codes, Long activityId, String resultsInd, String userId, LocalDateTime now) {
    fundSrceRepository.saveAll(
        IntStream.range(0, codes.size())
            .mapToObj(
                index ->
                    ActivityTuFundSrceEntity.builder()
                        .activityTreatmentUnitId(activityId)
                        .resultsInd(resultsInd)
                        .silvFundSrceCode(codes.get(index))
                        .fundSrceOrder((short) (index + 1))
                        .entryUserid(userId)
                        .entryTimestamp(now)
                        .build())
            .toList());
  }

  private void saveComment(String comment, Long activityId, String userId, LocalDateTime now) {
    if (comment == null || comment.isBlank()) {
      return;
    }
    Long commentId = commentRepository.nextCommentId();
    commentRepository.save(
        SilvicultureCommentEntity.builder()
            .id(commentId)
            .commentDate(now)
            .commentSourceCode(COMMENT_SOURCE_CODE)
            .commentTypeCode(COMMENT_TYPE_CODE)
            .comment(comment.trim())
            .entryUserId(userId)
            .entryTimestamp(now)
            .updateUserId(userId)
            .updateTimestamp(now)
            .revision(1L)
            .build());
    commentLinkRepository.save(
        ActivityTuCommentLinkEntity.builder()
            .activityTreatmentUnitId(activityId)
            .silvicultureCommentId(commentId)
            .build());
  }

  // RESULTS also bumps the opening revision when one of its activities is saved
  private void touchOpening(OpeningEntity opening, String userId, LocalDateTime now) {
    opening.setUpdateUserId(userId);
    opening.setUpdateTimestamp(now);
    opening.setRevisionCount(
        opening.getRevisionCount() == null ? 1 : opening.getRevisionCount() + 1);
    openingRepository.save(opening);
  }

  private Integer toWholeDollars(BigDecimal amount) {
    return amount == null ? null : amount.intValueExact();
  }
}
