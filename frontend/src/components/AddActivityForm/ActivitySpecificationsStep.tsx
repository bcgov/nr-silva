import React, { useState } from "react";
import {
  Column,
  FileUploaderDropContainer,
  FileUploaderItem,
  InlineLoading,
  InlineNotification,
  Stack,
} from "@carbon/react";
import StatusTextInput from "@/components/common/StatusTextInput";
import MapPreview from "@/components/MapPreview";
import { useBasicSilvBaseCodes } from "@/hooks/useActivityCodes";
import { MAX_FILE_SIZE, ACCEPTED_FILE_TYPES, MAX_FILE_MB } from "@/components/CreateOpeningSteps/StepOne/constants";
import { ActivityDefinitionType, ActivityFormType } from "@/screens/CreateActivity/definitions";
import StepHeader from "./StepHeader";

type ActivitySpecificationsStepProps = {
  definition: ActivityDefinitionType;
  form: ActivityFormType;
  setForm: React.Dispatch<React.SetStateAction<ActivityFormType>>;
  uploadError?: string;
  onUploadErrorDismiss?: () => void;
  onFileAdded: (file: File) => void;
  isUploading: boolean;
};

const validateFile = (file: File) => {
  if (file.size > MAX_FILE_SIZE) return `"${file.name}" exceeds ${MAX_FILE_MB} MB.`;
  const name = file.name.toLowerCase();
  if (![".geojson", ".gml", ".json"].some((ext) => name.endsWith(ext))) {
    return "File not supported. Please upload a valid file type: GeoJSON, GML.";
  }
  return null;
};

const ActivitySpecificationsStep = ({
  definition,
  form,
  setForm,
  uploadError,
  onUploadErrorDismiss,
  onFileAdded,
  isUploading,
}: ActivitySpecificationsStepProps) => {
  const [fileError, setFileError] = useState<string | null>(null);
  const baseCodesQuery = useBasicSilvBaseCodes();
  const baseDescription = baseCodesQuery.data?.find((base) => base.code === definition.baseCode)?.description;

  const setFile = (value?: File, isInvalid = false) => setForm((prev) => ({
    ...prev,
    file: { ...prev.file, value, validatedObj: undefined, isInvalid },
  }));

  const handleAddFile = (addedFiles: File[]) => {
    setFileError(null);
    const file = addedFiles?.[0];
    if (!file) return;

    const error = validateFile(file);
    if (error) {
      setFile(undefined, true);
      setFileError(error);
      return;
    }

    setFile(file);
    onFileAdded(file);
  };

  const handleFileDelete = () => {
    setFileError(null);
    onUploadErrorDismiss?.();
    setFile(undefined);
  };

  const handleNotificationDismiss = () => {
    setFileError(null);
    onUploadErrorDismiss?.();
  };

  const validated = form.file?.validatedObj;
  // Stays invalid after the upload notification is dismissed, until the file is removed or replaced.
  const isFileInvalid = !isUploading && (!!uploadError || !!form.file?.isInvalid);

  return (
    <>
      <StepHeader
        title="Activity specifications"
        subtitle={
          baseDescription
            ? `Upload the activity map for the ${baseDescription.toLowerCase()} area.`
            : 'Upload the activity map for this activity.'
        }
      />

      <Column sm={4} md={8} lg={16}>
        <Stack gap={6} className="file-uploader-container">
          {uploadError || fileError ? (
            <InlineNotification
              kind="error"
              lowContrast
              title={uploadError ? "File upload failed" : "Invalid file"}
              subtitle={uploadError || fileError || ''}
              onCloseButtonClick={handleNotificationDismiss}
            />
          ) : null}

          <div className="file-uploader-title">
            <label htmlFor="activity-spatial-file-drop-container" className="default-label">
              Upload activity map
            </label>
            <p className="file-type-p">Supported file types are .GeoJSON and .GML</p>
          </div>

          {form.file?.value ? (
            <FileUploaderItem
              className="default-file-uploader-item"
              name={form.file.value.name}
              status={isUploading ? "uploading" : "edit"}
              onDelete={handleFileDelete}
              invalid={isFileInvalid}
              errorSubject={uploadError || (isFileInvalid ? "Remove or replace the invalid activity map" : undefined)}
            />
          ) : (
            <FileUploaderDropContainer
              id="activity-spatial-file-drop-container"
              accept={ACCEPTED_FILE_TYPES}
              multiple={false}
              disabled={isUploading}
              labelText={`Drag and drop the map file here or click to upload (max ${MAX_FILE_MB} MB)`}
              onAddFiles={(_evt, { addedFiles }) => handleAddFile(addedFiles)}
              maxFileSize={MAX_FILE_SIZE}
            />
          )}

          {isUploading ? <InlineLoading description="Validating file…" status="active" /> : null}

          <MapPreview
            geojson={validated?.geoJson as GeoJSON.FeatureCollection ?? null}
            openingGeojson={validated?.openingGeoJson as GeoJSON.FeatureCollection ?? null}
            mapType="activity"
          />
        </Stack>
      </Column>

      {validated ? (
        <Column sm={4} md={4} lg={8}>
          <StatusTextInput
            id="activity-map-area-input"
            labelText="Activity map area (ha)"
            value={validated.geometryArea ?? ''}
            helperText="Calculated from the uploaded activity map"
            status="readonly"
          />
        </Column>
      ) : null}
    </>
  );
};

export default ActivitySpecificationsStep;
