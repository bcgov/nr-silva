import React from "react";
import { Grid } from "@carbon/react";
import { ActivityDefinitionType, ActivityFormType } from "@/screens/CreateActivity/definitions";
import { ACTIVITY_STEPS } from "@/screens/CreateActivity/constants";
import GeneralInformationStep from "./GeneralInformationStep";
import ActivitySpecificationsStep from "./ActivitySpecificationsStep";
import ReviewStep from "./ReviewStep";

import './styles.scss';

export { default as ActivityDefinitionCard } from "./ActivityDefinitionCard";

type AddActivityFormProps = {
  openingId: number;
  step: number;
  definition: ActivityDefinitionType;
  form: ActivityFormType;
  setForm: React.Dispatch<React.SetStateAction<ActivityFormType>>;
  openingGrossArea?: number | null;
  showRequiredError?: boolean;
  onRequiredErrorDismiss?: () => void;
  uploadError?: string;
  onUploadErrorDismiss?: () => void;
  onFileAdded: (file: File) => void;
  isUploading: boolean;
  onEditDefinition: () => void;
  onEditStep: (step: number) => void;
};

/** Renders the current Add activity wizard step. */
const AddActivityForm = ({
  openingId,
  step,
  definition,
  form,
  setForm,
  openingGrossArea,
  showRequiredError,
  onRequiredErrorDismiss,
  uploadError,
  onUploadErrorDismiss,
  onFileAdded,
  isUploading,
  onEditDefinition,
  onEditStep,
}: AddActivityFormProps) => (
  <Grid className="add-activity-form-grid">
    {step === ACTIVITY_STEPS.generalInformation ? (
      <GeneralInformationStep
        definition={definition}
        form={form}
        setForm={setForm}
        openingGrossArea={openingGrossArea}
        showRequiredError={showRequiredError}
        onRequiredErrorDismiss={onRequiredErrorDismiss}
      />
    ) : null}
    {step === ACTIVITY_STEPS.activitySpecifications ? (
      <ActivitySpecificationsStep
        openingId={openingId}
        definition={definition}
        form={form}
        setForm={setForm}
        openingGrossArea={openingGrossArea}
        showRequiredError={showRequiredError}
        onRequiredErrorDismiss={onRequiredErrorDismiss}
        uploadError={uploadError}
        onUploadErrorDismiss={onUploadErrorDismiss}
        onFileAdded={onFileAdded}
        isUploading={isUploading}
      />
    ) : null}
    {step === ACTIVITY_STEPS.review ? (
      <ReviewStep
        definition={definition}
        form={form}
        setForm={setForm}
        onEditDefinition={onEditDefinition}
        onEditStep={onEditStep}
      />
    ) : null}
  </Grid>
);

export default AddActivityForm;
