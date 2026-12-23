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
  CreatePlantingStockDto,
  CreatePlantingUnitDto,
} from '@/services/OpenApi';
import {
  ActivityDefinitionType,
  ActivityFormType,
  ActivityStatusValue,
  PlantingStockFormType,
  PlantingUnitFormType,
} from './definitions';
import {
  ACTIVITY_DEFINITION_PARAMS,
  AREA_MAX_DECIMALS,
  AREA_MAX_INTEGER_DIGITS,
  COMMENT_MAX_LEN,
  COST_MAX_INTEGER_DIGITS,
  LICENSEE_ACTIVITY_ID_MAX_LEN,
  MAX_MULTISELECT_ITEMS,
  NON_PLANTING_METHOD_CODES,
  NON_PLANTING_TECHNIQUE_CODES,
  NUMBER_PLANTED_MAX_DIGITS,
  PLANTING_BASE_CODE,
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

export const ACTIVITY_SPECIFICATIONS_FIELDS: ActivityFormField[] = ['file', 'plantingUnits'];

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
  definition: ActivityDefinitionType,
  form: ActivityFormType,
  fields: ActivityFormField[],
  openingGrossArea?: number | null,
): { isValid: boolean; form: ActivityFormType; firstInvalidId?: string } {
  const updated = { ...form };
  const flatFields = fields.filter((field) => field !== 'plantingUnits');
  const invalidFields = flatFields.filter((field) => isFieldInvalid(field, definition.status, form, openingGrossArea));

  flatFields.forEach((field) => setFieldInvalid(updated, field, invalidFields.includes(field)));
  let firstInvalidId = invalidFields.map((field) => form[field]?.id).find(Boolean);

  let isPlantingValid = true;
  if (fields.includes('plantingUnits') && isPlantingDefinition(definition)) {
    const planting = validatePlantingUnits(definition, form.plantingUnits ?? [], openingGrossArea);
    updated.plantingUnits = planting.units;
    isPlantingValid = !planting.firstInvalidId;
    firstInvalidId ??= planting.firstInvalidId;
  }

  return {
    isValid: invalidFields.length === 0 && isPlantingValid,
    form: updated,
    firstInvalidId,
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
    plantingUnits: buildPlantingPayload(definition, form.plantingUnits).plantingUnits,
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
    || form.plantingUnits?.some((unit) => !isBlankPlantingUnit(unit))
  );
}

/* ------------------------------------------------------------------ */
/* Planting (PL)                                                       */
/* ------------------------------------------------------------------ */

let plantingKeySequence = 0;

/** Unique React key for a new planting unit or stock. */
export const newPlantingKey = (kind: 'unit' | 'stock') => `planting-${kind}-${++plantingKeySequence}`;

export const isPlantingDefinition = (definition: Pick<ActivityDefinitionType, 'baseCode'>) =>
  definition.baseCode === PLANTING_BASE_CODE;

/** False for Planting activities that plant no trees; their units and stocks are optional. */
export const plantsTrees = (definition: Pick<ActivityDefinitionType, 'techniqueCode' | 'methodCode'>) =>
  !NON_PLANTING_TECHNIQUE_CODES.has(definition.techniqueCode ?? '')
  && !NON_PLANTING_METHOD_CODES.has(definition.methodCode ?? '');

/** Card ID of a unit; errors scroll here because a collapsed unit hides its inputs. */
export const plantingUnitElementId = (unitIndex: number) => `planting-unit-${unitIndex}`;

export const plantingFieldId = (unitIndex: number, field: string, stockIndex?: number) => (
  stockIndex === undefined
    ? `${plantingUnitElementId(unitIndex)}-${field}`
    : `${plantingUnitElementId(unitIndex)}-stock-${stockIndex}-${field}`
);

export const getTotalPlanted = (unit: PlantingUnitFormType) =>
  unit.stocks.reduce((total, stock) => total + (Number(stock.numberPlanted.value) || 0), 0);

export const isBlankPlantingStock = (stock: PlantingStockFormType) => !(
  stock.method.value
  || stock.seedlotNumber.value
  || stock.requestId.value
  || stock.numberPlanted.value
  || stock.numberBeyondTransferLimit.value
);

export const isBlankPlantingUnit = (unit: PlantingUnitFormType) =>
  !unit.plantedArea.value && !unit.file.value && unit.stocks.every(isBlankPlantingStock);

/** The seedlot number or request ID entered for the stock's method. */
export const getLotInput = (stock: PlantingStockFormType) => (
  stock.method.value === CreatePlantingStockDto.method.SEEDLOT ? stock.seedlotNumber.value : stock.requestId.value
)?.trim();

const isLotResolved = (stock: PlantingStockFormType) =>
  stock.lookup?.status === 'found' && stock.lookup.input === getLotInput(stock);

/**
 * Position of an earlier stock of the unit that resolved to the same lot. A request counts as its lot,
 * so a lot cannot be entered twice in a unit, by seedlot or by request ID.
 */
export const findDuplicateLotStock = (unit: PlantingUnitFormType, stockIndex: number) => {
  const stock = unit.stocks[stockIndex];
  const lot = stock?.lookup?.lot;
  if (!stock || !lot || !isLotResolved(stock)) return -1;
  return unit.stocks.findIndex((other, index) => (
    index < stockIndex
    && isLotResolved(other)
    && other.lookup?.lot?.lotType === lot.lotType
    && other.lookup?.lot?.lotNumber === lot.lotNumber
  ));
};

const isWholeNumber = (value: string) => isValidDecimalInput(value, NUMBER_PLANTED_MAX_DIGITS, 0);

const withInvalid = <T>(input: { isInvalid?: boolean; value?: T }, isInvalid: boolean) => ({ ...input, isInvalid });

const validatePlantingStock = (
  unit: PlantingUnitFormType,
  stock: PlantingStockFormType,
  stockIndex: number,
  plants: boolean,
): PlantingStockFormType => {
  const skip = !plants && isBlankPlantingStock(stock);
  const method = stock.method.value;
  const isLotInvalid = !isLotResolved(stock) || findDuplicateLotStock(unit, stockIndex) >= 0;
  const planted = stock.numberPlanted.value;
  const isPlantedInvalid = !planted || !isWholeNumber(planted) || (plants && Number(planted) === 0);
  const beyond = stock.numberBeyondTransferLimit.value;
  const isBeyondInvalid = !!beyond
    && (!isWholeNumber(beyond) || (!isPlantedInvalid && Number(beyond) > Number(planted)));

  return {
    ...stock,
    method: withInvalid(stock.method, !skip && !method),
    seedlotNumber: withInvalid(stock.seedlotNumber, !skip && method === CreatePlantingStockDto.method.SEEDLOT && isLotInvalid),
    requestId: withInvalid(stock.requestId, !skip && method === CreatePlantingStockDto.method.REQUEST_ID && isLotInvalid),
    numberPlanted: withInvalid(stock.numberPlanted, !skip && isPlantedInvalid),
    numberBeyondTransferLimit: withInvalid(stock.numberBeyondTransferLimit, !skip && isBeyondInvalid),
  };
};

export const plantingStockHasError = (stock: PlantingStockFormType) => [
  stock.method,
  stock.seedlotNumber,
  stock.requestId,
  stock.numberPlanted,
  stock.numberBeyondTransferLimit,
].some((input) => input.isInvalid);

export const plantingUnitHasError = (unit: PlantingUnitFormType) =>
  !!unit.plantedArea.isInvalid || !!unit.file.isInvalid || unit.stocks.some(plantingStockHasError);

const validatePlantingUnit = (
  unit: PlantingUnitFormType,
  plants: boolean,
  openingGrossArea?: number | null,
): PlantingUnitFormType => {
  const skip = !plants && isBlankPlantingUnit(unit);
  const area = unit.plantedArea.value;
  return {
    ...unit,
    plantedArea: withInvalid(
      unit.plantedArea,
      !skip && (!area || !isValidArea(area) || exceedsGrossArea(area, openingGrossArea)),
    ),
    file: withInvalid(unit.file, !skip && !!unit.file.value && !unit.file.validatedObj),
    stocks: unit.stocks.map((stock, stockIndex) => validatePlantingStock(unit, stock, stockIndex, plants && !skip)),
  };
};

/** Validates every planting unit against the backend's rules, flagging each invalid input. */
export const validatePlantingUnits = (
  definition: ActivityDefinitionType,
  units: PlantingUnitFormType[],
  openingGrossArea?: number | null,
): { units: PlantingUnitFormType[]; firstInvalidId?: string } => {
  const plants = plantsTrees(definition);
  const validated = units.map((unit) => validatePlantingUnit(unit, plants, openingGrossArea));
  const firstInvalidIndex = validated.findIndex(plantingUnitHasError);
  return {
    units: validated,
    firstInvalidId: firstInvalidIndex >= 0 ? plantingUnitElementId(firstInvalidIndex) : undefined,
  };
};

/**
 * Builds the planting units of the request and the unit maps to upload with it; a unit references its map by
 * position in `unitFiles`. Blank units and stocks are left out when the activity plants no trees.
 */
export const buildPlantingPayload = (
  definition: ActivityDefinitionType,
  units: PlantingUnitFormType[] = [],
): { plantingUnits?: CreatePlantingUnitDto[]; unitFiles: File[] } => {
  if (!isPlantingDefinition(definition)) return { plantingUnits: undefined, unitFiles: [] };
  const plants = plantsTrees(definition);
  const unitFiles: File[] = [];

  const plantingUnits = units
    .filter((unit) => plants || !isBlankPlantingUnit(unit))
    .map((unit): CreatePlantingUnitDto => {
      let fileIndex: number | undefined;
      if (unit.file.value && unit.file.validatedObj) {
        fileIndex = unitFiles.length;
        unitFiles.push(unit.file.value);
      }
      return {
        plantedArea: Number(unit.plantedArea.value),
        fileIndex,
        stocks: unit.stocks
          .filter((stock) => plants || !isBlankPlantingStock(stock))
          .map((stock): CreatePlantingStockDto => {
            const isSeedlot = stock.method.value === CreatePlantingStockDto.method.SEEDLOT;
            return {
              method: stock.method.value ?? CreatePlantingStockDto.method.SEEDLOT,
              seedlotNumber: isSeedlot ? stock.seedlotNumber.value?.trim() : undefined,
              requestId: isSeedlot ? undefined : stock.requestId.value?.trim(),
              numberPlanted: Number(stock.numberPlanted.value),
              numberBeyondTransferLimit: stock.numberBeyondTransferLimit.value
                ? Number(stock.numberBeyondTransferLimit.value)
                : undefined,
            };
          }),
      };
    });

  return { plantingUnits: plantingUnits.length ? plantingUnits : undefined, unitFiles };
};

/** Whether a unit map is still being validated or a SPAR lookup is still running. */
export const isPlantingBusy = (form: ActivityFormType) => (form.plantingUnits ?? []).some((unit) => (
  (!!unit.file.value && !unit.file.validatedObj && !unit.file.isInvalid && !unit.uploadError)
  || unit.stocks.some((stock) => stock.lookup?.status === 'loading')
));

export const updatePlantingUnit = (
  form: ActivityFormType,
  unitKey: string,
  update: (unit: PlantingUnitFormType) => PlantingUnitFormType,
): ActivityFormType => ({
  ...form,
  plantingUnits: form.plantingUnits?.map((unit) => (unit.key === unitKey ? update(unit) : unit)),
});

export const updatePlantingStock = (
  form: ActivityFormType,
  unitKey: string,
  stockKey: string,
  update: (stock: PlantingStockFormType) => PlantingStockFormType,
): ActivityFormType => updatePlantingUnit(form, unitKey, (unit) => ({
  ...unit,
  stocks: unit.stocks.map((stock) => (stock.key === stockKey ? update(stock) : stock)),
}));
