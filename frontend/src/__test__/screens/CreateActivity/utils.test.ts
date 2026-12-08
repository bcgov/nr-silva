import { describe, it, expect } from 'vitest';
import { DateTime } from 'luxon';
import {
  buildActivityDefinitionParams,
  buildCreateActivityPayload,
  GENERAL_INFORMATION_FIELDS,
  getApiErrorMessage,
  getMethodOptions,
  getTechniqueOptions,
  hasActivityFormData,
  parseActivityDefinitionParams,
  validateActivityDefinition,
  validateActivityFields,
} from '../../../screens/CreateActivity/utils';
import { DefaultActivityForm } from '../../../screens/CreateActivity/constants';
import { ActivityDefinitionType, ActivityFormType } from '../../../screens/CreateActivity/definitions';
import { ActivityBaseOptionsDto, ActivityTechniqueMethodDto, ApiError } from '../../../services/OpenApi';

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
    const result = validateActivityFields('PLANNED', makeForm({
      plannedDate: { id: 'pd', value: DateTime.now().toFormat('yyyy-MM-dd') },
    }), GENERAL_INFORMATION_FIELDS);
    expect(result.isValid).toBe(false);
    expect(result.form.plannedDate?.isInvalid).toBe(true);
    expect(result.form.plannedArea?.isInvalid).toBe(true);
    expect(result.form.completionDate?.isInvalid).toBe(false);

    const valid = validateActivityFields('PLANNED', makeForm({
      plannedDate: { id: 'pd', value: tomorrow },
      plannedArea: { id: 'pa', value: '1.5' },
    }), GENERAL_INFORMATION_FIELDS);
    expect(valid.isValid).toBe(true);
  });

  it('requires completion date and treated area for completed activities, but not planned fields', () => {
    const result = validateActivityFields('COMPLETED', makeForm(), GENERAL_INFORMATION_FIELDS);
    expect(result.form.completionDate?.isInvalid).toBe(true);
    expect(result.form.treatedArea?.isInvalid).toBe(true);
    expect(result.form.plannedDate?.isInvalid).toBe(false);
    expect(result.form.plannedArea?.isInvalid).toBe(false);
    expect(result.firstInvalidId).toBe(DefaultActivityForm.completionDate?.id);
  });

  it('requires a funding source and rejects too-precise areas and decimal costs', () => {
    const result = validateActivityFields('COMPLETED', makeForm({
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
    const above = validateActivityFields('COMPLETED', form, GENERAL_INFORMATION_FIELDS, 10);
    expect(above.form.plannedArea?.isInvalid).toBe(true);
    expect(above.form.treatedArea?.isInvalid).toBe(true);

    expect(validateActivityFields('COMPLETED', form, GENERAL_INFORMATION_FIELDS, 10.1).isValid).toBe(true);
    expect(validateActivityFields('COMPLETED', form, GENERAL_INFORMATION_FIELDS, null).isValid).toBe(true);
  });

  it('only validates the requested fields', () => {
    const form = makeForm({ file: { id: 'file', value: new File(['x'], 'a.geojson') } });
    expect(validateActivityFields('PLANNED', form, ['file']).isValid).toBe(false);
    expect(validateActivityFields('PLANNED', form, ['comment']).isValid).toBe(true);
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
