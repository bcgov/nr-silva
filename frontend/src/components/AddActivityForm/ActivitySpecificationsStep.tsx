import React from "react";
import { Column } from "@carbon/react";
import StatusTextInput from "@/components/common/StatusTextInput";
import SpatialFileUploader from "@/components/common/SpatialFileUploader";
import { useBasicSilvBaseCodes } from "@/hooks/useActivityCodes";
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

const ActivitySpecificationsStep = ({
  definition,
  form,
  setForm,
  uploadError,
  onUploadErrorDismiss,
  onFileAdded,
  isUploading,
}: ActivitySpecificationsStepProps) => {
  const baseCodesQuery = useBasicSilvBaseCodes();
  const baseDescription = baseCodesQuery.data?.find((base) => base.code === definition.baseCode)?.description;

  const setFile = (value?: File, isInvalid = false) => setForm((prev) => ({
    ...prev,
    file: { ...prev.file, value, validatedObj: undefined, isInvalid },
  }));

  const validated = form.file?.validatedObj;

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
        <SpatialFileUploader
          id="activity-spatial-file-drop-container"
          label="Upload activity map"
          file={form.file}
          onFileChange={setFile}
          onFileAdded={onFileAdded}
          isUploading={isUploading}
          uploadError={uploadError}
          onUploadErrorDismiss={onUploadErrorDismiss}
          invalidFileMessage="Remove or replace the invalid activity map"
          geojson={validated?.geoJson as GeoJSON.FeatureCollection ?? null}
          openingGeojson={validated?.openingGeoJson as GeoJSON.FeatureCollection ?? null}
          mapType="activity"
        />
      </Column>

      {validated ? (
        <Column sm={4} md={4} lg={8} max={4}>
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
