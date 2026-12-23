import React from "react";
import { Button, Column, Stack, TextArea } from "@carbon/react";
import { Edit, EventSchedule, Identification, ListChecked, Map as MapIcon, Money, Task } from "@carbon/icons-react";
import { CardContainer, CardTitle } from "@/components/Card";
import DisplayField from "@/components/DisplayField";
import { useActivityOptions, useActivitySilvBaseCodes } from "@/hooks/useActivityCodes";
import { PLACE_HOLDER } from "@/constants";
import { formatLocalDate } from "@/utils/DateUtils";
import { CodeDescriptionDto } from "@/services/OpenApi";
import { ActivityDefinitionType, ActivityFormType } from "@/screens/CreateActivity/definitions";
import { ACTIVITY_STEPS, COMMENT_MAX_LEN } from "@/screens/CreateActivity/constants";
import { getActivityStatusLabel, getCodeLabel, isPlantingDefinition, plantsTrees } from "@/screens/CreateActivity/utils";
import PlantingReview from "./PlantingReview";
import StepHeader from "./StepHeader";

type ReviewStepProps = {
  definition: ActivityDefinitionType;
  form: ActivityFormType;
  setForm: React.Dispatch<React.SetStateAction<ActivityFormType>>;
  onEditDefinition: () => void;
  onEditStep: (step: number) => void;
};

type ReviewSectionProps = {
  title: string;
  subtitle: string;
  editText: string;
  onEdit: () => void;
  children: React.ReactNode;
};

const ReviewSection = ({ title, subtitle, editText, onEdit, children }: ReviewSectionProps) => (
  <Column sm={4} md={8} lg={16}>
    <CardContainer className="activity-review-card">
      <Column sm={4} md={8} lg={16}>
        <CardTitle title={title} subtitle={subtitle} />
      </Column>
      {children}
      <Column sm={4} md={8} lg={16}>
        <Button kind="tertiary" size="sm" renderIcon={Edit} onClick={onEdit}>
          {editText}
        </Button>
      </Column>
    </CardContainer>
  </Column>
);

const ReviewSubsection = ({ icon, title, children }: { icon: React.ReactNode; title: string; children?: React.ReactNode }) => (
  <Column sm={4} md={8} lg={16}>
    <Stack gap={5}>
      <h4 className="activity-review-subtitle">
        {icon}
        {title}
      </h4>
      {children}
    </Stack>
  </Column>
);

const Divider = () => (
  <Column sm={4} md={8} lg={16}>
    <hr className="default-hr" />
  </Column>
);

const renderCodeLines = (items: CodeDescriptionDto[], codes: string[]) => (
  codes.length
    ? codes.map((code) => <div key={code}>{getCodeLabel(items, code)}</div>)
    : PLACE_HOLDER
);

const ReviewStep = ({ definition, form, setForm, onEditDefinition, onEditStep }: ReviewStepProps) => {
  const baseCodesQuery = useActivitySilvBaseCodes();
  const optionsQuery = useActivityOptions(definition.baseCode);
  const combinations = optionsQuery.data?.techniqueMethods ?? [];
  const isCompleted = definition.status === 'COMPLETED';
  const isPlanting = isPlantingDefinition(definition);

  return (
    <>
      <StepHeader title="Review" subtitle='Make any changes by using the "Edit" buttons in each section below.' />

      <ReviewSection
        title="Activity details"
        subtitle="Status, base and objectives defined when the activity was started"
        editText="Edit activity details"
        onEdit={onEditDefinition}
      >
        <ReviewSubsection icon={<Task />} title={getCodeLabel(baseCodesQuery.data, definition.baseCode)}>
          <div className="activity-review-lines">
            <div>{getActivityStatusLabel(definition.status)}</div>
            {definition.techniqueCode ? (
              <div>{getCodeLabel(combinations.map((c) => c.technique), definition.techniqueCode)}</div>
            ) : null}
            {definition.methodCode ? (
              <div>{getCodeLabel(combinations.map((c) => c.method), definition.methodCode)}</div>
            ) : null}
          </div>
        </ReviewSubsection>
        <Divider />
        <ReviewSubsection icon={<ListChecked />} title="Objectives">
          <div className="activity-review-lines">
            {renderCodeLines(optionsQuery.data?.objectives ?? [], definition.objectiveCodes)}
          </div>
        </ReviewSubsection>
      </ReviewSection>

      <ReviewSection
        title="General information"
        subtitle="Funding sources, schedule and licensee details"
        editText="Edit general information"
        onEdit={() => onEditStep(ACTIVITY_STEPS.generalInformation)}
      >
        <ReviewSubsection icon={<Money />} title="Funding">
          <DisplayField
            label="Funding sources"
            value={renderCodeLines(optionsQuery.data?.fundingSources ?? [], form.fundingSourceCodes?.value ?? [])}
          />
          <DisplayField label="Project number" value={form.projectNumber?.value} />
        </ReviewSubsection>
        <Divider />
        <ReviewSubsection icon={<EventSchedule />} title="Schedule and area">
          {isCompleted ? (
            <>
              <DisplayField label="Completion date" value={formatLocalDate(form.completionDate?.value, true)} />
              <DisplayField label="Treated area (ha)" value={form.treatedArea?.value} />
              <DisplayField label="Actual cost ($)" value={form.actualCost?.value} />
            </>
          ) : null}
          <DisplayField label="Planned date" value={formatLocalDate(form.plannedDate?.value, true)} />
          <DisplayField label="Planned area (ha)" value={form.plannedArea?.value} />
          <DisplayField label="Planned cost ($)" value={form.plannedCost?.value} />
        </ReviewSubsection>
        <Divider />
        <ReviewSubsection icon={<Identification />} title="Licensee details">
          <DisplayField label="Licensee activity ID" value={form.licenseeActivityId?.value} />
        </ReviewSubsection>
      </ReviewSection>

      <ReviewSection
        title="Activity specifications"
        subtitle={isPlanting ? 'Units, stocks and the uploaded activity maps' : 'Uploaded activity map and the area returned by it'}
        editText="Edit activity specifications"
        onEdit={() => onEditStep(ACTIVITY_STEPS.activitySpecifications)}
      >
        {isPlanting ? (
          <PlantingReview units={form.plantingUnits ?? []} plants={plantsTrees(definition)} />
        ) : (
          <ReviewSubsection icon={<MapIcon />} title="Activity map">
            <DisplayField label="File" value={form.file?.value?.name} />
            <DisplayField label="Activity map area (ha)" value={form.file?.validatedObj?.geometryArea} />
          </ReviewSubsection>
        )}
      </ReviewSection>

      <Column sm={4} md={8} lg={16}>
        <TextArea
          id={form.comment?.id ?? 'activity-comment-input'}
          labelText="Comment"
          enableCounter
          maxCount={COMMENT_MAX_LEN}
          value={form.comment?.value ?? ''}
          invalid={form.comment?.isInvalid}
          invalidText={`Comment must be ${COMMENT_MAX_LEN} characters or fewer`}
          onChange={(e) => setForm((prev) => ({
            ...prev,
            comment: { ...prev.comment, value: e.target.value || undefined, isInvalid: false },
          }))}
        />
      </Column>
    </>
  );
};

export default ReviewStep;
