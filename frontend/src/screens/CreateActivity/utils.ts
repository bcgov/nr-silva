import { DateTime } from 'luxon';
import { generatePath } from 'react-router-dom';
import { API_DATE_FORMAT, PLACE_HOLDER } from '@/constants';
import { CREATE_ACTIVITY_PATH } from '@/routes/paths';
import { isValidDecimalInput } from '@/utils/InputUtils';
import { codeDescriptionToDisplayText } from '@/utils/multiSelectUtils';
import {
  ActivityBaseOptionsDto,
  ActivityTechniqueMethodDto,
  ApiError,
  CodeDescriptionDto,
  CreateActivityRequestDto,
} from '@/services/OpenApi';
import { ActivityDefinitionType, ActivityFormType, ActivityStatusValue } from './definitions';
import {
  ACTIVITY_DEFINITION_PARAMS,
  AREA_MAX_DECIMALS,
  AREA_MAX_INTEGER_DIGITS,
  COMMENT_MAX_LEN,
  COST_MAX_INTEGER_DIGITS,
  LICENSEE_ACTIVITY_ID_MAX_LEN,
  MAX_MULTISELECT_ITEMS,
  PROJECT_NUMBER_MAX_LEN,
} from './constants';

/** Returns the API's useful error detail when it is available. */
export const getApiErrorMessage = (error: unknown, fallback: string) => {
  if (!(error instanceof ApiError)) return fallback;
  const body = error.body as { detail?: string; message?: string } | undefined;
  return body?.detail ?? body?.message ?? fallback;
};

/* ------------------------------------------------------------------ */
/* Activity definition (setup modal + query params)                    */
/* ------------------------------------------------------------------ */

const isActivityStatus = (value?: string | null): value is ActivityStatusValue =>
  value === 'PLANNED' || value === 'COMPLETED';

/** Reads the activity definition from the wizard's query params; unknown statuses are dropped. */
export const parseActivityDefinitionParams = (params: URLSearchParams): Partial<ActivityDefinitionType> => {
  const status = params.get(ACTIVITY_DEFINITION_PARAMS.status);
  return {
    status: isActivityStatus(status) ? status : undefined,
    baseCode: params.get(ACTIVITY_DEFINITION_PARAMS.base) || undefined,
    techniqueCode: params.get(ACTIVITY_DEFINITION_PARAMS.technique) || undefined,
    methodCode: params.get(ACTIVITY_DEFINITION_PARAMS.method) || undefined,
    objectiveCodes: params.getAll(ACTIVITY_DEFINITION_PARAMS.objectives).filter(Boolean),
  };
};

export const buildActivityDefinitionParams = (definition: ActivityDefinitionType): URLSearchParams => {
  const params = new URLSearchParams({ [ACTIVITY_DEFINITION_PARAMS.status]: definition.status });
  if (definition.baseCode) params.set(ACTIVITY_DEFINITION_PARAMS.base, definition.baseCode);
  if (definition.techniqueCode) params.set(ACTIVITY_DEFINITION_PARAMS.technique, definition.techniqueCode);
  if (definition.methodCode) params.set(ACTIVITY_DEFINITION_PARAMS.method, definition.methodCode);
  definition.objectiveCodes.forEach((code) => params.append(ACTIVITY_DEFINITION_PARAMS.objectives, code));
  return params;
};

export const getCreateActivityPath = (openingId: number | string, definition: ActivityDefinitionType) =>
  `${generatePath(CREATE_ACTIVITY_PATH, { openingId: String(openingId) })}?${buildActivityDefinitionParams(definition).toString()}`;

// The generated client types technique/method as non-null, but the API sends null when a combination has none.
const codeOf = (item?: CodeDescriptionDto | null) => item?.code ?? undefined;

const uniqueByCode = (items: (CodeDescriptionDto | null | undefined)[]): CodeDescriptionDto[] => {
  const seen = new Set<string>();
  return items.filter((item): item is CodeDescriptionDto => {
    if (!item?.code || seen.has(item.code)) return false;
    seen.add(item.code);
    return true;
  });
};

/** Techniques that appear in at least one valid combination for the base. */
export const getTechniqueOptions = (combinations: ActivityTechniqueMethodDto[] = []) =>
  uniqueByCode(combinations.map((c) => c.technique));

/** Methods valid for the selected technique (or for "no technique" when none is selected). */
export const getMethodOptions = (combinations: ActivityTechniqueMethodDto[] = [], techniqueCode?: string) =>
  uniqueByCode(combinations.filter((c) => codeOf(c.technique) === techniqueCode).map((c) => c.method));

export const isValidTechniqueMethod = (
  combinations: ActivityTechniqueMethodDto[] = [],
  techniqueCode?: string,
  methodCode?: string,
) => combinations.some((c) => codeOf(c.technique) === techniqueCode && codeOf(c.method) === methodCode);

export type ActivityDefinitionErrors = Partial<Record<'baseCode' | 'techniqueCode' | 'methodCode' | 'objectiveCodes', string>>;

/**
 * Validates a definition against the base's options, mirroring the backend xref rules:
 * the (technique, method) pair must be a valid combination for the base, and objectives must belong to the base.
 */
export const validateActivityDefinition = (
  definition: Partial<ActivityDefinitionType>,
  options?: ActivityBaseOptionsDto,
  allowedBaseCodes?: string[],
): ActivityDefinitionErrors => {
  const errors: ActivityDefinitionErrors = {};
  const { baseCode, techniqueCode, methodCode, objectiveCodes = [] } = definition;

  if (!baseCode || (allowedBaseCodes && !allowedBaseCodes.includes(baseCode))) {
    errors.baseCode = 'Select an activity base';
    return errors;
  }
  if (!options) return errors;

  const combinations = options.techniqueMethods;
  if (combinations.length === 0) {
    errors.baseCode = 'This base has no valid technique and method combinations';
  } else if (!isValidTechniqueMethod(combinations, techniqueCode, methodCode)) {
    const hasTechnique = techniqueCode !== undefined;
    if (hasTechnique && !getTechniqueOptions(combinations).some((t) => t.code === techniqueCode)) {
      errors.techniqueCode = 'Select a valid technique';
    } else if (!hasTechnique && getMethodOptions(combinations).length === 0) {
      errors.techniqueCode = 'Select a technique';
    } else {
      errors.methodCode = methodCode ? 'Select a valid method' : 'Select a method';
    }
  }

  const validObjectives = new Set(options.objectives.map((o) => o.code));
  if (objectiveCodes.length > MAX_MULTISELECT_ITEMS || objectiveCodes.some((code) => !validObjectives.has(code))) {
    errors.objectiveCodes = `Select up to ${MAX_MULTISELECT_ITEMS} valid objectives`;
  }

  return errors;
};

/** "CODE - Description" for a code, falling back to the raw code when its description is unavailable. */
export const getCodeLabel = (items: (CodeDescriptionDto | null | undefined)[] = [], code?: string) => {
  if (!code) return PLACE_HOLDER;
  const match = items.find((item) => item?.code === code);
  return match ? codeDescriptionToDisplayText(match) : code;
};

export const getActivityStatusLabel = (status?: ActivityStatusValue) => {
  if (status === 'PLANNED') return 'Planned';
  if (status === 'COMPLETED') return 'Completed';
  return PLACE_HOLDER;
};

/* ------------------------------------------------------------------ */
/* Wizard steps                                                        */
/* ------------------------------------------------------------------ */

type ActivityFormField = keyof ActivityFormType;

export const GENERAL_INFORMATION_FIELDS: ActivityFormField[] = [
  'fundingSourceCodes',
  'projectNumber',
  'completionDate',
  'treatedArea',
  'actualCost',
  'plannedDate',
  'plannedArea',
  'plannedCost',
  'licenseeActivityId',
];

export const ACTIVITY_SPECIFICATIONS_FIELDS: ActivityFormField[] = ['file'];

export const REVIEW_FIELDS: ActivityFormField[] = ['comment'];

const isValidArea = (value: string) => isValidDecimalInput(value, AREA_MAX_INTEGER_DIGITS, AREA_MAX_DECIMALS) && Number(value) > 0;
const isValidCost = (value: string) => isValidDecimalInput(value, COST_MAX_INTEGER_DIGITS, 0) && Number(value) >= 0;
const exceeds = (value: string | undefined, max: number) => !!value && value.length > max;

/** True when the area is above the opening gross area; never true when the gross area is unknown. */
export const exceedsGrossArea = (value?: string, openingGrossArea?: number | null) => (
  openingGrossArea != null && !!value && Number(value) > openingGrossArea
);

const isPlannedDateInvalid = (status: ActivityStatusValue, value?: string) => {
  const parsed = value ? DateTime.fromFormat(value, API_DATE_FORMAT) : null;
  // Only required (and future-dated) when planned; completed activities accept any date or none.
  if (status === 'PLANNED') {
    return !parsed?.isValid || parsed < DateTime.now().plus({ days: 1 }).startOf('day');
  }
  return !!parsed && !parsed.isValid;
};

/**
 * Field validity against the backend's `CreateActivityRequestDto` rules. Format constraints apply to any
 * value present; required-ness depends on the status.
 */
const isFieldInvalid = (
  field: ActivityFormField,
  status: ActivityStatusValue,
  form: ActivityFormType,
  openingGrossArea?: number | null,
): boolean => {
  const isPlanned = status === 'PLANNED';
  const isCompleted = status === 'COMPLETED';

  switch (field) {
    case 'fundingSourceCodes': {
      const count = form.fundingSourceCodes?.value?.length ?? 0;
      return count === 0 || count > MAX_MULTISELECT_ITEMS;
    }
    case 'projectNumber':
      return exceeds(form.projectNumber?.value, PROJECT_NUMBER_MAX_LEN);
    case 'licenseeActivityId':
      return exceeds(form.licenseeActivityId?.value, LICENSEE_ACTIVITY_ID_MAX_LEN);
    case 'comment':
      return exceeds(form.comment?.value, COMMENT_MAX_LEN);
    case 'plannedDate':
      return isPlannedDateInvalid(status, form.plannedDate?.value);
    case 'plannedArea': {
      const value = form.plannedArea?.value;
      return (isPlanned && !value) || (!!value && !isValidArea(value)) || exceedsGrossArea(value, openingGrossArea);
    }
    case 'plannedCost':
      return !!form.plannedCost?.value && !isValidCost(form.plannedCost.value);
    case 'completionDate':
      return isCompleted && !form.completionDate?.value;
    case 'treatedArea': {
      const value = form.treatedArea?.value;
      return isCompleted && (!value || !isValidArea(value) || exceedsGrossArea(value, openingGrossArea));
    }
    case 'actualCost':
      return isCompleted && !!form.actualCost?.value && !isValidCost(form.actualCost.value);
    case 'file':
      return !!form.file?.value && !form.file.validatedObj;
    default:
      return false;
  }
};

const setFieldInvalid = <K extends ActivityFormField>(form: ActivityFormType, field: K, isInvalid: boolean) => {
  const current = form[field];
  if (current) form[field] = { ...current, isInvalid };
};

/**
 * Validates the given fields, flagging each one's `isInvalid` and clearing stale errors. Areas are
 * only checked against the opening gross area when it is known.
 */
export function validateActivityFields(
  status: ActivityStatusValue,
  form: ActivityFormType,
  fields: ActivityFormField[],
  openingGrossArea?: number | null,
): { isValid: boolean; form: ActivityFormType; firstInvalidId?: string } {
  const updated = { ...form };
  const invalidFields = fields.filter((field) => isFieldInvalid(field, status, form, openingGrossArea));

  fields.forEach((field) => setFieldInvalid(updated, field, invalidFields.includes(field)));

  return {
    isValid: invalidFields.length === 0,
    form: updated,
    firstInvalidId: invalidFields.map((field) => form[field]?.id).find(Boolean),
  };
}

/**
 * Builds the create-activity request payload. Completion-only fields are only sent when
 * completed, since the backend rejects them for planned activities.
 */
export function buildCreateActivityPayload(
  definition: ActivityDefinitionType,
  form: ActivityFormType,
): CreateActivityRequestDto {
  const isPlanned = definition.status === 'PLANNED';
  const toNumber = (value?: string) => (value ? Number(value) : undefined);

  return {
    status: isPlanned ? CreateActivityRequestDto.status.PLANNED : CreateActivityRequestDto.status.COMPLETED,
    baseCode: definition.baseCode ?? '',
    techniqueCode: definition.techniqueCode || undefined,
    methodCode: definition.methodCode || undefined,
    objectiveCodes: definition.objectiveCodes.length ? definition.objectiveCodes : undefined,
    fundingSourceCodes: form.fundingSourceCodes?.value ?? [],
    projectNumber: form.projectNumber?.value || undefined,
    licenseeActivityId: form.licenseeActivityId?.value || undefined,
    comment: form.comment?.value || undefined,
    plannedDate: form.plannedDate?.value || undefined,
    plannedArea: toNumber(form.plannedArea?.value),
    plannedCost: toNumber(form.plannedCost?.value),
    completionDate: isPlanned ? undefined : form.completionDate?.value,
    treatedArea: isPlanned ? undefined : toNumber(form.treatedArea?.value),
    actualCost: isPlanned ? undefined : toNumber(form.actualCost?.value),
  };
}

/** Whether the user has entered anything in the wizard steps. */
export function hasActivityFormData(form: ActivityFormType): boolean {
  return Boolean(
    form.fundingSourceCodes?.value?.length
    || form.projectNumber?.value
    || form.licenseeActivityId?.value
    || form.comment?.value
    || form.plannedDate?.value
    || form.plannedArea?.value
    || form.plannedCost?.value
    || form.completionDate?.value
    || form.treatedArea?.value
    || form.actualCost?.value
    || form.file?.value
  );
}
