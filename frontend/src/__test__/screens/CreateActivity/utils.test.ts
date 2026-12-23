import { describe, it, expect } from 'vitest';
import { DateTime } from 'luxon';
import {
  buildActivityDefinitionParams,
  ACTIVITY_SPECIFICATIONS_FIELDS,
  buildCreateActivityPayload,
  buildPlantingPayload,
  GENERAL_INFORMATION_FIELDS,
  getApiErrorMessage,
  getMethodOptions,
  getTechniqueOptions,
  hasActivityFormData,
  parseActivityDefinitionParams,
  validateActivityDefinition,
  validateActivityFields,
} from '../../../screens/CreateActivity/utils';
import { createPlantingStock, createPlantingUnit, DefaultActivityForm } from '../../../screens/CreateActivity/constants';
import {
  ActivityDefinitionType,
  ActivityFormType,
  PlantingStockFormType,
  PlantingUnitFormType,
} from '../../../screens/CreateActivity/definitions';
import {
  ActivityBaseOptionsDto,
  ActivityTechniqueMethodDto,
  ApiError,
  CreatePlantingStockDto,
} from '../../../services/OpenApi';

const makeApiError = (body: unknown) =>
  new ApiError(
    { method: 'POST', url: '/x' },
    { url: '/x', ok: false, status: 400, statusText: 'Bad', body },
    'Bad Request'
  );

const code = (c: string) => ({ code: c, description: `Desc ${c}` });
// The API sends null technique/method for combinations without one.
const combo = (technique: string | null, method: string | null) =>
  ({ technique: technique ? code(technique) : null, method: method ? code(method) : null }) as unknown as ActivityTechniqueMethodDto;

const options = (techniqueMethods: ActivityTechniqueMethodDto[]): ActivityBaseOptionsDto => ({
  techniqueMethods,
  objectives: [code('O1'), code('O2')],
  fundingSources: [code('VG')],
});

const tomorrow = DateTime.now().plus({ days: 1 }).toFormat('yyyy-MM-dd');

const PLANNED_SU: ActivityDefinitionType = { status: 'PLANNED', baseCode: 'SU', objectiveCodes: [] };
const COMPLETED_SU: ActivityDefinitionType = { status: 'COMPLETED', baseCode: 'SU', objectiveCodes: [] };

const makeForm = (overrides: ActivityFormType = {}): ActivityFormType => ({
  ...structuredClone(DefaultActivityForm),
  fundingSourceCodes: { id: 'f', value: ['VG'] },
  ...overrides,
});

describe('getApiErrorMessage', () => {
  it('prefers detail, then message, then fallback', () => {
    expect(getApiErrorMessage(new Error('x'), 'fb')).toBe('fb');
    expect(getApiErrorMessage(makeApiError({ detail: 'd', message: 'm' }), 'fb')).toBe('d');
    expect(getApiErrorMessage(makeApiError({ message: 'm' }), 'fb')).toBe('m');
    expect(getApiErrorMessage(makeApiError({}), 'fb')).toBe('fb');
  });
});

describe('activity definition params', () => {
  it('round-trips a definition including repeated objectives', () => {
    const definition: ActivityDefinitionType = {
      status: 'COMPLETED', baseCode: 'SU', techniqueCode: 'T1', methodCode: 'M1', objectiveCodes: ['O1', 'O2'],
    };
    expect(parseActivityDefinitionParams(buildActivityDefinitionParams(definition))).toEqual(definition);
  });

  it('drops unknown statuses and empty values', () => {
    expect(parseActivityDefinitionParams(new URLSearchParams('status=FOO&base=&objectives='))).toEqual({
      status: undefined, baseCode: undefined, techniqueCode: undefined, methodCode: undefined, objectiveCodes: [],
    });
  });
});

describe('technique/method options', () => {
  const combos = [combo('T1', 'M1'), combo('T1', 'M2'), combo(null, 'M3'), combo('T2', null)];

  it('lists unique techniques and methods for the selected technique', () => {
    expect(getTechniqueOptions(combos).map((t) => t.code)).toEqual(['T1', 'T2']);
    expect(getMethodOptions(combos, 'T1').map((m) => m.code)).toEqual(['M1', 'M2']);
    expect(getMethodOptions(combos).map((m) => m.code)).toEqual(['M3']);
    expect(getMethodOptions(combos, 'T2')).toEqual([]);
  });
});

describe('validateActivityDefinition', () => {
  it('accepts a basic base whose only combination is null/null (e.g. survey)', () => {
    expect(validateActivityDefinition({ baseCode: 'SU', objectiveCodes: [] }, options([combo(null, null)]), ['SU'])).toEqual({});
  });

  it('rejects missing or disallowed bases', () => {
    expect(validateActivityDefinition({ objectiveCodes: [] })).toHaveProperty('baseCode');
    expect(validateActivityDefinition({ baseCode: 'PL', objectiveCodes: [] }, undefined, ['SU'])).toHaveProperty('baseCode');
  });

  it('flags a missing method when the technique requires one', () => {
    const errors = validateActivityDefinition(
      { baseCode: 'SP', techniqueCode: 'T1', objectiveCodes: [] },
      options([combo('T1', 'M1')]),
    );
    expect(errors).toEqual({ methodCode: 'Select a method' });
  });

  it('flags a missing technique when no combination works without one', () => {
    expect(validateActivityDefinition({ baseCode: 'SP', objectiveCodes: [] }, options([combo('T1', 'M1')])))
      .toEqual({ techniqueCode: 'Select a technique' });
  });

  it('flags objectives not valid for the base', () => {
    expect(validateActivityDefinition({ baseCode: 'SU', objectiveCodes: ['X'] }, options([combo(null, null)])))
      .toHaveProperty('objectiveCodes');
  });
});

describe('validateActivityFields', () => {
  it('requires planned date (from tomorrow) and planned area for planned activities', () => {
    const result = validateActivityFields(PLANNED_SU, makeForm({
      plannedDate: { id: 'pd', value: DateTime.now().toFormat('yyyy-MM-dd') },
    }), GENERAL_INFORMATION_FIELDS);
    expect(result.isValid).toBe(false);
    expect(result.form.plannedDate?.isInvalid).toBe(true);
    expect(result.form.plannedArea?.isInvalid).toBe(true);
    expect(result.form.completionDate?.isInvalid).toBe(false);

    const valid = validateActivityFields(PLANNED_SU, makeForm({
      plannedDate: { id: 'pd', value: tomorrow },
      plannedArea: { id: 'pa', value: '1.5' },
    }), GENERAL_INFORMATION_FIELDS);
    expect(valid.isValid).toBe(true);
  });

  it('requires completion date and treated area for completed activities, but not planned fields', () => {
    const result = validateActivityFields(COMPLETED_SU, makeForm(), GENERAL_INFORMATION_FIELDS);
    expect(result.form.completionDate?.isInvalid).toBe(true);
    expect(result.form.treatedArea?.isInvalid).toBe(true);
    expect(result.form.plannedDate?.isInvalid).toBe(false);
    expect(result.form.plannedArea?.isInvalid).toBe(false);
    expect(result.firstInvalidId).toBe(DefaultActivityForm.completionDate?.id);
  });

  it('requires a funding source and rejects too-precise areas and decimal costs', () => {
    const result = validateActivityFields(COMPLETED_SU, makeForm({
      fundingSourceCodes: { id: 'f', value: [] },
      completionDate: { id: 'cd', value: '2024-01-01' },
      treatedArea: { id: 'ta', value: '1.25' },
      actualCost: { id: 'ac', value: '10.5' },
    }), GENERAL_INFORMATION_FIELDS);
    expect(result.form.fundingSourceCodes?.isInvalid).toBe(true);
    expect(result.form.treatedArea?.isInvalid).toBe(true);
    expect(result.form.actualCost?.isInvalid).toBe(true);
    expect(result.firstInvalidId).toBe('f');
  });

  it('rejects planned and treated areas above the opening gross area, unless it is unknown', () => {
    const form = makeForm({
      completionDate: { id: 'cd', value: '2024-01-01' },
      plannedArea: { id: 'pa', value: '10.1' },
      treatedArea: { id: 'ta', value: '10.1' },
    });
    const above = validateActivityFields(COMPLETED_SU, form, GENERAL_INFORMATION_FIELDS, 10);
    expect(above.form.plannedArea?.isInvalid).toBe(true);
    expect(above.form.treatedArea?.isInvalid).toBe(true);

    expect(validateActivityFields(COMPLETED_SU, form, GENERAL_INFORMATION_FIELDS, 10.1).isValid).toBe(true);
    expect(validateActivityFields(COMPLETED_SU, form, GENERAL_INFORMATION_FIELDS, null).isValid).toBe(true);
  });

  it('only validates the requested fields', () => {
    const form = makeForm({ file: { id: 'file', value: new File(['x'], 'a.geojson') } });
    expect(validateActivityFields(PLANNED_SU, form, ['file']).isValid).toBe(false);
    expect(validateActivityFields(PLANNED_SU, form, ['comment']).isValid).toBe(true);
  });
});

describe('buildCreateActivityPayload', () => {
  const form = makeForm({
    plannedDate: { id: 'pd', value: tomorrow },
    plannedArea: { id: 'pa', value: '2.5' },
    completionDate: { id: 'cd', value: '2024-01-01' },
    treatedArea: { id: 'ta', value: '3' },
    actualCost: { id: 'ac', value: '100' },
  });

  it('merges the definition and omits completion fields when planned', () => {
    const payload = buildCreateActivityPayload({ status: 'PLANNED', baseCode: 'SU', objectiveCodes: [] }, form);
    expect(payload).toMatchObject({
      status: 'PLANNED', baseCode: 'SU', techniqueCode: undefined, objectiveCodes: undefined,
      fundingSourceCodes: ['VG'], plannedDate: tomorrow, plannedArea: 2.5,
      completionDate: undefined, treatedArea: undefined, actualCost: undefined,
    });
  });

  it('sends completion fields when completed', () => {
    const payload = buildCreateActivityPayload(
      { status: 'COMPLETED', baseCode: 'SP', techniqueCode: 'T1', methodCode: 'M1', objectiveCodes: ['O1'] },
      form,
    );
    expect(payload).toMatchObject({
      status: 'COMPLETED', techniqueCode: 'T1', methodCode: 'M1', objectiveCodes: ['O1'],
      completionDate: '2024-01-01', treatedArea: 3, actualCost: 100,
    });
  });
});

describe('hasActivityFormData', () => {
  it('detects entered step data', () => {
    expect(hasActivityFormData(structuredClone(DefaultActivityForm))).toBe(false);
    expect(hasActivityFormData(makeForm())).toBe(true);
  });
});

describe('planting units', () => {
  const PLANTING: ActivityDefinitionType = { status: 'PLANNED', baseCode: 'PL', objectiveCodes: [] };
  // Cone collection plants no trees, so its units and stocks are optional.
  const CONE_COLLECTION: ActivityDefinitionType = { ...PLANTING, techniqueCode: 'CG' };

  const seedlotStock = (key: string, lotNumber: string, numberPlanted = '20'): PlantingStockFormType => ({
    ...createPlantingStock(key),
    method: { value: CreatePlantingStockDto.method.SEEDLOT },
    seedlotNumber: { value: ` ${lotNumber} ` },
    lookup: {
      input: lotNumber,
      status: 'found',
      lot: { lotNumber, lotType: 'SEEDLOT', speciesCode: 'AC', speciesDescription: 'Poplar' },
    },
    numberPlanted: { value: numberPlanted },
  });

  const unit = (key: string, stocks: PlantingStockFormType[], plantedArea?: string): PlantingUnitFormType => ({
    ...createPlantingUnit(key, `${key}-stock`),
    plantedArea: { value: plantedArea },
    stocks,
  });

  const validate = (definition: ActivityDefinitionType, plantingUnits: PlantingUnitFormType[], grossArea?: number) =>
    validateActivityFields(definition, makeForm({ plantingUnits }), ACTIVITY_SPECIFICATIONS_FIELDS, grossArea);

  it('accepts a complete unit and flags the missing planted area, method and number planted', () => {
    expect(validate(PLANTING, [unit('u1', [seedlotStock('s1', '63155')], '4.5')]).isValid).toBe(true);

    const result = validate(PLANTING, [unit('u1', [createPlantingStock('s1')])]);
    expect(result.isValid).toBe(false);
    expect(result.firstInvalidId).toBe('planting-unit-0');
    const [validated] = result.form.plantingUnits!;
    expect(validated!.plantedArea.isInvalid).toBe(true);
    expect(validated!.stocks[0]!.method.isInvalid).toBe(true);
    expect(validated!.stocks[0]!.numberPlanted.isInvalid).toBe(true);
  });

  it('requires the lot to be found in SPAR, once per unit', () => {
    const notLookedUp = { ...seedlotStock('s1', '63155'), lookup: undefined };
    expect(validate(PLANTING, [unit('u1', [notLookedUp], '1')]).form.plantingUnits![0]!.stocks[0]!.seedlotNumber.isInvalid).toBe(true);

    const duplicate = validate(PLANTING, [unit('u1', [seedlotStock('s1', '63155'), seedlotStock('s2', '63155')], '1')]);
    expect(duplicate.form.plantingUnits![0]!.stocks.map((stock) => stock.seedlotNumber.isInvalid)).toEqual([false, true]);
  });

  it('rejects a planted area above the opening gross area and more stock beyond the transfer limit than planted', () => {
    const stock = { ...seedlotStock('s1', '63155', '10'), numberBeyondTransferLimit: { value: '11' } };
    const [validated] = validate(PLANTING, [unit('u1', [stock], '80')], 79.4).form.plantingUnits!;
    expect(validated!.plantedArea.isInvalid).toBe(true);
    expect(validated!.stocks[0]!.numberBeyondTransferLimit.isInvalid).toBe(true);
  });

  it('allows 0 planted and blank units only when the activity plants no trees', () => {
    const zero = [unit('u1', [seedlotStock('s1', '63155', '0')], '1')];
    expect(validate(PLANTING, zero).isValid).toBe(false);
    expect(validate(CONE_COLLECTION, zero).isValid).toBe(true);

    const blank = [unit('u1', [createPlantingStock('s1')])];
    expect(validate(PLANTING, blank).isValid).toBe(false);
    expect(validate(CONE_COLLECTION, blank).isValid).toBe(true);
    expect(buildPlantingPayload(CONE_COLLECTION, blank).plantingUnits).toBeUndefined();
  });

  it('references each validated unit map by its position in the uploaded files', () => {
    const map = new File(['{}'], 'unit2.geojson');
    const withMap = {
      ...unit('u2', [seedlotStock('s2', 'V1200')], '2'),
      file: { value: map, validatedObj: { geometryArea: 2, geoJson: {} } },
    } as PlantingUnitFormType;
    const requestStock: PlantingStockFormType = {
      ...seedlotStock('s1', '63155'),
      method: { value: CreatePlantingStockDto.method.REQUEST_ID },
      requestId: { value: '2006DCR0001A' },
      numberBeyondTransferLimit: { value: '5' },
    };

    const { plantingUnits, unitFiles } = buildPlantingPayload(PLANTING, [unit('u1', [requestStock], '1.5'), withMap]);

    expect(unitFiles).toEqual([map]);
    expect(plantingUnits).toEqual([
      {
        plantedArea: 1.5,
        fileIndex: undefined,
        stocks: [{
          method: 'REQUEST_ID', seedlotNumber: undefined, requestId: '2006DCR0001A', numberPlanted: 20, numberBeyondTransferLimit: 5,
        }],
      },
      {
        plantedArea: 2,
        fileIndex: 0,
        stocks: [{
          method: 'SEEDLOT', seedlotNumber: 'V1200', requestId: undefined, numberPlanted: 20, numberBeyondTransferLimit: undefined,
        }],
      },
    ]);
    expect(buildPlantingPayload(PLANNED_SU, [withMap])).toEqual({ plantingUnits: undefined, unitFiles: [] });
  });
});
