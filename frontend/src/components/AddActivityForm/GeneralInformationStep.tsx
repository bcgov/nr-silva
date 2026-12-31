import React from "react";
import { Column, DatePicker, DatePickerInput, TextInput } from "@carbon/react";
import { DateTime } from "luxon";
import RequiredLabel from "@/components/RequiredLabel";
import CappedMultiSelect from "@/components/common/CappedMultiSelect";
import { useActivityOptions } from "@/hooks/useActivityCodes";
import { DATE_PICKER_FORMAT } from "@/constants";
import { enforceDecimalInputOnKeyDown, enforceDecimalInputOnPaste } from "@/utils/InputUtils";
import { formatDatePickerDate, getDatePickerValue } from "@/utils/DateUtils";
import { ActivityDefinitionType, ActivityFormType } from "@/screens/CreateActivity/definitions";
import { exceedsGrossArea } from "@/screens/CreateActivity/utils";
import {
  AREA_MAX_DECIMALS,
  AREA_MAX_INTEGER_DIGITS,
  COST_MAX_INTEGER_DIGITS,
  LICENSEE_ACTIVITY_ID_MAX_LEN,
  MAX_MULTISELECT_ITEMS,
  PROJECT_NUMBER_MAX_LEN,
} from "@/screens/CreateActivity/constants";
import StepHeader from "./StepHeader";

type NumericField = 'plannedArea' | 'plannedCost' | 'treatedArea' | 'actualCost';
type DateField = 'plannedDate' | 'completionDate';

type GeneralInformationStepProps = {
  definition: ActivityDefinitionType;
  form: ActivityFormType;
  setForm: React.Dispatch<React.SetStateAction<ActivityFormType>>;
  openingGrossArea?: number | null;
  showRequiredError?: boolean;
  onRequiredErrorDismiss?: () => void;
};

const fieldLabel = (text: string, id: string, required: boolean) => (
  required ? <RequiredLabel htmlFor={id}>{text}</RequiredLabel> : text
);

const GeneralInformationStep = ({
  definition,
  form,
  setForm,
  openingGrossArea,
  showRequiredError,
  onRequiredErrorDismiss,
}: GeneralInformationStepProps) => {
  const optionsQuery = useActivityOptions(definition.baseCode);
  const isPlanned = definition.status === 'PLANNED';
  const isCompleted = definition.status === 'COMPLETED';

  const setValue = <K extends Exclude<keyof ActivityFormType, 'plantingUnits'>>(
    field: K,
    value: NonNullable<ActivityFormType[K]>['value'],
  ) =>
    setForm((prev) => ({ ...prev, [field]: { ...prev[field], value, isInvalid: false } }));

  const handleDateChange = (field: DateField) => (dates?: Date[]) => setValue(field, formatDatePickerDate(dates));

  /** Numeric inputs stay uncontrolled so the paste guard can rewrite the value; state syncs on blur. */
  const renderNumericInput = (
    field: NumericField,
    label: React.ReactNode,
    invalidText: string,
    helperText?: string,
  ) => {
    const isArea = field === 'plannedArea' || field === 'treatedArea';
    const maxInteger = isArea ? AREA_MAX_INTEGER_DIGITS : COST_MAX_INTEGER_DIGITS;
    const maxDecimals = isArea ? AREA_MAX_DECIMALS : 0;
    const input = form[field];

    return (
      <TextInput
        id={input?.id ?? field}
        labelText={label}
        defaultValue={input?.value ?? ''}
        inputMode={isArea ? 'decimal' : 'numeric'}
        helperText={helperText}
        invalid={input?.isInvalid}
        invalidText={invalidText}
        onKeyDown={(e) => enforceDecimalInputOnKeyDown(e, maxInteger, maxDecimals)}
        onPaste={(e) => enforceDecimalInputOnPaste(e.currentTarget, e, maxInteger, maxDecimals)}
        onBlur={(e) => {
          const value = e.target.value || undefined;
          setForm((prev) => ({
            ...prev,
            [field]: { ...prev[field], value, isInvalid: isArea && exceedsGrossArea(value, openingGrossArea) },
          }));
        }}
      />
    );
  };

  const renderDateInput = (
    field: DateField,
    text: string,
    required: boolean,
    invalidText: string,
    options?: { minDate?: string; helperText?: string },
  ) => {
    const input = form[field];
    const id = input?.id ?? field;
    return (
      <DatePicker
        datePickerType="single"
        dateFormat="Y/m/d"
        minDate={options?.minDate}
        value={getDatePickerValue(input?.value)}
        onChange={handleDateChange(field)}
      >
        <DatePickerInput
          id={id}
          size="md"
          placeholder="yyyy/mm/dd"
          labelText={fieldLabel(text, id, required)}
          helperText={options?.helperText}
          invalid={input?.isInvalid}
          invalidText={invalidText}
        />
      </DatePicker>
    );
  };

  const missingOr = (value: string | undefined, missingText: string, formatText: string) => (
    value ? formatText : missingText
  );

  const areaInvalidText = (value: string | undefined, missingText: string) => (
    exceedsGrossArea(value, openingGrossArea)
      ? `Must not exceed the opening gross area of ${openingGrossArea} ha`
      : missingOr(value, missingText, 'Must be greater than 0')
  );

  const plannedRow = (
    <>
      <Column sm={4} md={4} lg={8}>
        {renderDateInput(
          'plannedDate',
          'Planned date',
          isPlanned,
          isPlanned ? missingOr(form.plannedDate?.value, 'Enter the planned date', 'Planned date must be after today') : 'Invalid date',
          isPlanned
            ? {
              minDate: DateTime.now().plus({ days: 1 }).toFormat(DATE_PICKER_FORMAT),
              helperText: 'Select a date starting from tomorrow',
            }
            : undefined,
        )}
      </Column>
      <Column sm={2} md={2} lg={4}>
        {renderNumericInput(
          'plannedArea',
          fieldLabel('Planned area (ha)', form.plannedArea?.id ?? '', isPlanned),
          areaInvalidText(form.plannedArea?.value, 'Enter the planned area'),
        )}
      </Column>
      <Column sm={2} md={2} lg={4}>
        {renderNumericInput('plannedCost', 'Planned cost ($)', 'Must be a whole number', 'Whole numbers only')}
      </Column>
    </>
  );

  return (
    <>
      <StepHeader
        title="General information"
        subtitle={
          isCompleted
            ? "Add the activity's funding, completion and planned schedule, area and licensee details."
            : "Add the activity's funding, schedule, area and licensee details."
        }
        showRequiredError={showRequiredError}
        onRequiredErrorDismiss={onRequiredErrorDismiss}
      />

      <Column sm={4} md={8} lg={16}>
        <h3 className="default-heading-20px">Funding</h3>
      </Column>
      <Column sm={4} md={8} lg={16}>
        <CappedMultiSelect
          id={form.fundingSourceCodes?.id ?? 'activity-funding-source-input'}
          titleText={
            <RequiredLabel id="activity-funding-source-label" htmlFor={form.fundingSourceCodes?.id}>
              Funding sources
            </RequiredLabel>
          }
          items={optionsQuery.data?.fundingSources ?? []}
          selectedCodes={form.fundingSourceCodes?.value ?? []}
          maxItems={MAX_MULTISELECT_ITEMS}
          onChange={(codes) => setValue('fundingSourceCodes', codes)}
          invalid={form.fundingSourceCodes?.isInvalid}
          invalidText="Enter the funding source"
          showSkeleton={optionsQuery.isLoading}
        />
      </Column>
      <Column sm={4} md={8} lg={16}>
        <TextInput
          id={form.projectNumber?.id ?? 'activity-project-number-input'}
          labelText="Project number"
          placeholder="Enter project number"
          value={form.projectNumber?.value ?? ''}
          maxLength={PROJECT_NUMBER_MAX_LEN}
          onChange={(e) => setValue('projectNumber', e.target.value || undefined)}
        />
      </Column>

      <Column sm={4} md={8} lg={16}>
        <hr className="default-hr" />
      </Column>

      <Column sm={4} md={8} lg={16}>
        <h3 className="default-heading-20px">Schedule and area</h3>
      </Column>
      {isCompleted ? (
        <>
          <Column sm={4} md={4} lg={8}>
            {renderDateInput('completionDate', 'Completion date', true, 'Enter the completion date')}
          </Column>
          <Column sm={2} md={2} lg={4}>
            {renderNumericInput(
              'treatedArea',
              fieldLabel('Treated area (ha)', form.treatedArea?.id ?? '', true),
              areaInvalidText(form.treatedArea?.value, 'Enter the treated area'),
            )}
          </Column>
          <Column sm={2} md={2} lg={4}>
            {renderNumericInput('actualCost', 'Actual cost ($)', 'Must be a whole number', 'Whole numbers only')}
          </Column>
        </>
      ) : null}
      {plannedRow}

      <Column sm={4} md={8} lg={16}>
        <hr className="default-hr" />
      </Column>

      <Column sm={4} md={8} lg={16}>
        <h3 className="default-heading-20px">Licensee details</h3>
      </Column>
      <Column sm={4} md={8} lg={16}>
        <TextInput
          id={form.licenseeActivityId?.id ?? 'activity-licensee-id-input'}
          labelText="Licensee activity ID"
          placeholder="Enter licensee activity ID"
          value={form.licenseeActivityId?.value ?? ''}
          maxLength={LICENSEE_ACTIVITY_ID_MAX_LEN}
          onChange={(e) => setValue('licenseeActivityId', e.target.value || undefined)}
        />
      </Column>
    </>
  );
};

export default GeneralInformationStep;
