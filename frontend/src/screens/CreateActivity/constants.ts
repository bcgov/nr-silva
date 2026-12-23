import { BreadCrumbType } from "@/types/BreadCrumbTypes";
import { CREATE_ACTIVITY_PATH, OPENING_DETAILS_PATH, OPENINGS_PATH } from "@/routes/paths";
import { generatePath } from "react-router-dom";
import { ActivityDefinitionType, ActivityFormType, PlantingStockFormType, PlantingUnitFormType } from "./definitions";

export const getAddActivityCrumbs = (openingId: string): BreadCrumbType[] => [
  {
    name: 'Openings',
    path: OPENINGS_PATH
  },
  {
    name: `Opening ${openingId}`,
    path: `${generatePath(OPENING_DETAILS_PATH, { openingId })}?tab=activities`
  },
  {
    name: 'Add activity',
    path: generatePath(CREATE_ACTIVITY_PATH, { openingId })
  }
] as const;

/** Bases that cannot be created yet: Direct seeding. Disturbances (DN) are excluded separately. */
export const UNSUPPORTED_SILV_BASE_CODES = new Set(['DS']);

export const PLANTING_BASE_CODE = 'PL';

/** Planting activities that plant no trees (see IS_PLANT_STOCK_MANDATORY in RESULTS); units and stocks are optional. */
export const NON_PLANTING_TECHNIQUE_CODES = new Set(['CG', 'SE']);
export const NON_PLANTING_METHOD_CODES = new Set(['BAGS', 'LAYOT', 'VEXAR']);

export const MAX_MULTISELECT_ITEMS = 5;

export const PROJECT_NUMBER_MAX_LEN = 10;
export const LICENSEE_ACTIVITY_ID_MAX_LEN = 30;
export const COMMENT_MAX_LEN = 2000;
export const AREA_MAX_INTEGER_DIGITS = 10;
export const AREA_MAX_DECIMALS = 1;
export const COST_MAX_INTEGER_DIGITS = 9;
export const NUMBER_PLANTED_MAX_DIGITS = 10;

/** Query param keys carrying the activity definition into the wizard page. */
export const ACTIVITY_DEFINITION_PARAMS = {
  status: 'status',
  base: 'base',
  technique: 'technique',
  method: 'method',
  objectives: 'objectives',
} as const;

export const ACTIVITY_STEPS = {
  generalInformation: 0,
  activitySpecifications: 1,
  review: 2,
} as const;

export const DefaultActivityDefinition: ActivityDefinitionType = {
  status: 'PLANNED',
  objectiveCodes: [],
};

export const createPlantingStock = (key: string): PlantingStockFormType => ({
  key,
  method: {},
  seedlotNumber: {},
  requestId: {},
  numberPlanted: {},
  numberBeyondTransferLimit: {},
});

export const createPlantingUnit = (key: string, stockKey: string): PlantingUnitFormType => ({
  key,
  plantedArea: {},
  plantedAreaRevision: 0,
  file: {},
  stocks: [createPlantingStock(stockKey)],
});

export const DefaultActivityForm: ActivityFormType = {
  fundingSourceCodes: { id: 'activity-funding-source-input', value: [] },
  projectNumber: { id: 'activity-project-number-input' },
  licenseeActivityId: { id: 'activity-licensee-id-input' },
  comment: { id: 'activity-comment-input' },
  plannedDate: { id: 'activity-planned-date-input' },
  plannedArea: { id: 'activity-planned-area-input' },
  plannedCost: { id: 'activity-planned-cost-input' },
  completionDate: { id: 'activity-completion-date-input' },
  treatedArea: { id: 'activity-treated-area-input' },
  actualCost: { id: 'activity-actual-cost-input' },
  file: { id: 'activity-spatial-file-drop-container' },
  plantingUnits: [createPlantingUnit('planting-unit-initial', 'planting-stock-initial')],
};
