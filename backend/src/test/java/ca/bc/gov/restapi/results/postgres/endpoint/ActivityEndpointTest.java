package ca.bc.gov.restapi.results.postgres.endpoint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ca.bc.gov.restapi.results.common.clamav.VirusScanService;
import ca.bc.gov.restapi.results.common.exception.VirusDetectedException;
import ca.bc.gov.restapi.results.postgres.SilvaPostgresConstants;
import ca.bc.gov.restapi.results.postgres.dto.ActivitySpatialUploadResponseDto;
import ca.bc.gov.restapi.results.postgres.dto.CreateActivityRequestDto;
import ca.bc.gov.restapi.results.postgres.dto.CreateActivityResponseDto;
import ca.bc.gov.restapi.results.postgres.enums.ActivityStatus;
import ca.bc.gov.restapi.results.postgres.service.ActivityBaseOptionsService;
import ca.bc.gov.restapi.results.postgres.service.ActivitySpatialUploadService;
import ca.bc.gov.restapi.results.postgres.service.CreateActivityService;
import ca.bc.gov.restapi.results.postgres.service.CreateActivityService.SpatialUpload;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Unit coverage for activity upload validation, scanning, and delegation. */
@DisplayName("Unit Test | ActivityEndpoint")
class ActivityEndpointTest {

  private static final byte[] FILE_BYTES = {1, 2, 3};
  private static final byte[] UNIT_FILE_BYTES = {4, 5};
  private static final Long OPENING_ID = 7L;
  private static final String DATA =
      """
      {"status":"PLANNED","baseCode":"HC","fundingSourceCodes":["BCP"],
       "plannedDate":"2999-01-01","plannedArea":1.5}
      """;
  private final ActivitySpatialUploadService uploadService =
      mock(ActivitySpatialUploadService.class);
  private final VirusScanService virusScanService = mock(VirusScanService.class);
  private final CreateActivityService createActivityService = mock(CreateActivityService.class);
  private final ActivityEndpoint endpoint =
      new ActivityEndpoint(
          uploadService,
          virusScanService,
          createActivityService,
          new ObjectMapper().findAndRegisterModules(),
          mock(ActivityBaseOptionsService.class));

  @Test
  void scansBeforeProcessingAndReturnsTheServiceResult() {
    MockMultipartFile file = new MockMultipartFile("file", "activity.geojson", null, FILE_BYTES);
    ActivitySpatialUploadResponseDto expected =
        new ActivitySpatialUploadResponseDto(
            new BigDecimal("4.3"), new ObjectMapper().createObjectNode(), null);
    when(uploadService.process(eq(OPENING_ID), eq("activity.geojson"), aryEq(FILE_BYTES)))
        .thenReturn(expected);

    assertThat(endpoint.uploadActivitySpatial(OPENING_ID, file)).isSameAs(expected);

    InOrder order = inOrder(virusScanService, uploadService);
    order.verify(virusScanService).scanOrThrow(aryEq(FILE_BYTES), eq("activity.geojson"));
    order
        .verify(uploadService)
        .process(eq(OPENING_ID), eq("activity.geojson"), aryEq(FILE_BYTES));
    order.verifyNoMoreInteractions();
  }

  @Test
  void rejectsNullFile() {
    assertThatThrownBy(() -> endpoint.uploadActivitySpatial(OPENING_ID, null))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> {
              assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(exception.getReason()).isEqualTo("Uploaded file is null or empty");
            });
    verifyNoInteractions(virusScanService, uploadService);
  }

  @Test
  void rejectsEmptyFile() {
    MockMultipartFile file = new MockMultipartFile("file", new byte[0]);

    assertThatThrownBy(() -> endpoint.uploadActivitySpatial(OPENING_ID, file))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    verifyNoInteractions(virusScanService, uploadService);
  }

  @Test
  void rejectsOversizedFileBeforeReadingOrScanning() throws IOException {
    MultipartFile file = mock(MultipartFile.class);
    when(file.getSize()).thenReturn(SilvaPostgresConstants.MAX_SPATIAL_FILE_SIZE_BYTES + 1L);

    assertThatThrownBy(() -> endpoint.uploadActivitySpatial(OPENING_ID, file))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> {
              assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(exception.getReason()).isEqualTo("File exceeds 25MB size limit");
            });
    verify(file, never()).getBytes();
    verifyNoInteractions(virusScanService, uploadService);
  }

  @Test
  void acceptsFileAtTheSizeLimit() throws IOException {
    MultipartFile file = mock(MultipartFile.class);
    when(file.getSize()).thenReturn(SilvaPostgresConstants.MAX_SPATIAL_FILE_SIZE_BYTES.longValue());
    when(file.getBytes()).thenReturn(FILE_BYTES);
    when(file.getOriginalFilename()).thenReturn("activity.geojson");

    endpoint.uploadActivitySpatial(OPENING_ID, file);

    verify(virusScanService).scanOrThrow(aryEq(FILE_BYTES), eq("activity.geojson"));
    verify(uploadService).process(eq(OPENING_ID), eq("activity.geojson"), aryEq(FILE_BYTES));
  }

  @Test
  void reportsReadFailureWithoutScanningOrProcessing() throws IOException {
    MultipartFile file = mock(MultipartFile.class);
    IOException failure = new IOException("read failed");
    when(file.getBytes()).thenThrow(failure);

    assertThatThrownBy(() -> endpoint.uploadActivitySpatial(OPENING_ID, file))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            exception -> {
              assertThat(exception.getStatusCode())
                  .isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
              assertThat(exception.getReason()).isEqualTo("Failed to read file: read failed");
              assertThat(exception.getCause()).isSameAs(failure);
            });
    verifyNoInteractions(virusScanService, uploadService);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"Virus detected: Eicar-Test-Signature", "Virus scan unavailable: refused"})
  void scanRejectionPreventsProcessing(String reason) {
    MockMultipartFile file = new MockMultipartFile("file", "activity.geojson", null, FILE_BYTES);
    VirusDetectedException failure = new VirusDetectedException(reason);
    doThrow(failure)
        .when(virusScanService)
        .scanOrThrow(aryEq(FILE_BYTES), eq("activity.geojson"));

    assertThatThrownBy(() -> endpoint.uploadActivitySpatial(OPENING_ID, file))
        .isSameAs(failure);
    verifyNoInteractions(uploadService);
  }

  @Test
  void preservesProcessingErrors() {
    MockMultipartFile file = new MockMultipartFile("file", "activity.geojson", null, FILE_BYTES);
    ResponseStatusException failure =
        new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid geometry");
    when(uploadService.process(eq(OPENING_ID), eq("activity.geojson"), aryEq(FILE_BYTES)))
        .thenThrow(failure);

    assertThatThrownBy(() -> endpoint.uploadActivitySpatial(OPENING_ID, file))
        .isSameAs(failure);
    verify(virusScanService).scanOrThrow(aryEq(FILE_BYTES), eq("activity.geojson"));
  }

  private SpatialUpload activityUploadPassedToService() {
    ArgumentCaptor<SpatialUpload> upload = ArgumentCaptor.forClass(SpatialUpload.class);
    verify(createActivityService)
        .createActivity(
            eq(OPENING_ID), any(CreateActivityRequestDto.class), upload.capture(), eq(List.of()));
    return upload.getValue();
  }

  private void verifyCreatedWithoutFiles() {
    verify(createActivityService)
        .createActivity(
            eq(OPENING_ID), any(CreateActivityRequestDto.class), isNull(), eq(List.of()));
  }

  @Test
  void createHandsTheServiceAReaderThatScansTheFile() {
    MockMultipartFile file = new MockMultipartFile("file", "activity.geojson", null, FILE_BYTES);
    CreateActivityResponseDto expected =
        new CreateActivityResponseDto(10L, 1L, ActivityStatus.PLANNED, "HC");
    when(createActivityService.createActivity(
            eq(OPENING_ID),
            any(CreateActivityRequestDto.class),
            any(SpatialUpload.class),
            eq(List.of())))
        .thenReturn(expected);

    assertThat(endpoint.createActivity(OPENING_ID, DATA, file, null)).isSameAs(expected);

    SpatialUpload upload = activityUploadPassedToService();
    // The file is not scanned by the endpoint; the service decides when to read it
    verifyNoInteractions(virusScanService);
    assertThat(upload.fileName()).isEqualTo("activity.geojson");
    assertThat(upload.reader().get()).containsExactly(FILE_BYTES);
    verify(virusScanService).scanOrThrow(aryEq(FILE_BYTES), eq("activity.geojson"));
  }

  @Test
  @SuppressWarnings("unchecked")
  void createHandsTheServiceTheUnitFilesByPosition() {
    MockMultipartFile first =
        new MockMultipartFile("unitFiles", "unit-1.geojson", null, FILE_BYTES);
    MockMultipartFile unselected = new MockMultipartFile("unitFiles", "", null, new byte[0]);
    MockMultipartFile third =
        new MockMultipartFile("unitFiles", "unit-3.geojson", null, UNIT_FILE_BYTES);

    endpoint.createActivity(OPENING_ID, DATA, null, List.of(first, unselected, third));

    ArgumentCaptor<List<SpatialUpload>> uploads = ArgumentCaptor.forClass(List.class);
    verify(createActivityService)
        .createActivity(
            eq(OPENING_ID), any(CreateActivityRequestDto.class), isNull(), uploads.capture());
    // An unselected part keeps its position, so units still reference the right file
    assertThat(uploads.getValue()).hasSize(3).element(1).isNull();
    verifyNoInteractions(virusScanService);
    assertThat(uploads.getValue().get(0).fileName()).isEqualTo("unit-1.geojson");
    assertThat(uploads.getValue().get(2).reader().get()).containsExactly(UNIT_FILE_BYTES);
    verify(virusScanService).scanOrThrow(aryEq(UNIT_FILE_BYTES), eq("unit-3.geojson"));
  }

  @Test
  void createParsesTheRequestData() {
    MockMultipartFile file = new MockMultipartFile("file", "activity.geojson", null, FILE_BYTES);

    endpoint.createActivity(OPENING_ID, DATA, file, null);

    ArgumentCaptor<CreateActivityRequestDto> request =
        ArgumentCaptor.forClass(CreateActivityRequestDto.class);
    verify(createActivityService)
        .createActivity(
            eq(OPENING_ID), request.capture(), any(SpatialUpload.class), eq(List.of()));
    assertThat(request.getValue().status()).isEqualTo(ActivityStatus.PLANNED);
    assertThat(request.getValue().plannedDate()).isEqualTo(LocalDate.of(2999, 1, 1));
    assertThat(request.getValue().plannedArea()).isEqualByComparingTo("1.5");
  }

  @Test
  void createWithoutFileSkipsTheScanner() {
    CreateActivityResponseDto expected =
        new CreateActivityResponseDto(10L, 1L, ActivityStatus.PLANNED, "HC");
    when(createActivityService.createActivity(
            eq(OPENING_ID), any(CreateActivityRequestDto.class), isNull(), eq(List.of())))
        .thenReturn(expected);

    assertThat(endpoint.createActivity(OPENING_ID, DATA, null, null)).isSameAs(expected);
    verifyNoInteractions(virusScanService, uploadService);
  }

  @Test
  void createIgnoresAnUnselectedFilePart() {
    MockMultipartFile noFile = new MockMultipartFile("file", "", null, new byte[0]);

    endpoint.createActivity(OPENING_ID, DATA, noFile, null);

    verifyCreatedWithoutFiles();
    verifyNoInteractions(virusScanService);
  }

  @Test
  void createIgnoresAnEmptyNamedFilePart() {
    MockMultipartFile empty = new MockMultipartFile("file", "activity.geojson", null, new byte[0]);

    endpoint.createActivity(OPENING_ID, DATA, empty, null);

    verifyCreatedWithoutFiles();
    verifyNoInteractions(virusScanService, uploadService);
  }

  @Test
  void createRejectsInvalidJsonBeforeAnythingElse() {
    MockMultipartFile file = new MockMultipartFile("file", "activity.geojson", null, FILE_BYTES);

    assertThatThrownBy(() -> endpoint.createActivity(OPENING_ID, "{not json", file, null))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e -> {
              assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(e.getReason()).startsWith("Invalid JSON in 'data'");
            });
    verifyNoInteractions(virusScanService, createActivityService);
  }

  @ParameterizedTest
  @CsvSource({"100.9, 0", "100, 0.9"})
  void createRejectsFractionalWholeNumbers(String numberPlanted, String fileIndex) {
    String data =
        """
        {"status":"PLANNED","baseCode":"PL","fundingSourceCodes":["BCP"],
         "plannedDate":"2999-01-01","plannedArea":1.5,
         "plantingUnits":[{"plantedArea":1.0,"fileIndex":%s,"stocks":[
           {"method":"SEEDLOT","seedlotNumber":"63155","numberPlanted":%s}]}]}
        """
            .formatted(fileIndex, numberPlanted);

    assertThatThrownBy(() -> endpoint.createActivity(OPENING_ID, data, null, null))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e -> {
              assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(e.getReason()).startsWith("Invalid JSON in 'data'");
            });
    verifyNoInteractions(createActivityService);
  }

  @Test
  void createRejectsAnUnknownStatus() {
    String data = DATA.replace("PLANNED", "DONE");

    assertThatThrownBy(() -> endpoint.createActivity(OPENING_ID, data, null, null))
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    verifyNoInteractions(createActivityService);
  }

  @Test
  void createReaderFailsWhenTheScannerRejectsTheFile() {
    MockMultipartFile file = new MockMultipartFile("file", "activity.geojson", null, FILE_BYTES);
    VirusDetectedException failure = new VirusDetectedException("Virus detected: Eicar");
    doThrow(failure)
        .when(virusScanService)
        .scanOrThrow(aryEq(FILE_BYTES), eq("activity.geojson"));

    endpoint.createActivity(OPENING_ID, DATA, file, null);

    Supplier<byte[]> reader = activityUploadPassedToService().reader();
    assertThatThrownBy(reader::get).isSameAs(failure);
  }

  @Test
  void createReaderRejectsAnOversizedFileBeforeReadingOrScanning() throws IOException {
    MultipartFile file = mock(MultipartFile.class);
    when(file.isEmpty()).thenReturn(false);
    when(file.getOriginalFilename()).thenReturn("activity.geojson");
    when(file.getSize()).thenReturn(SilvaPostgresConstants.MAX_SPATIAL_FILE_SIZE_BYTES + 1L);

    endpoint.createActivity(OPENING_ID, DATA, file, null);

    Supplier<byte[]> reader = activityUploadPassedToService().reader();
    assertThatThrownBy(reader::get)
        .isInstanceOfSatisfying(
            ResponseStatusException.class,
            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    verify(file, never()).getBytes();
    verifyNoInteractions(virusScanService);
  }
}
