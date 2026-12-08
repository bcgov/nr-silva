import { BreadCrumbType } from "@/types/BreadCrumbTypes";
import { CREATE_ACTIVITY_PATH, OPENING_DETAILS_PATH, OPENINGS_PATH } from "@/routes/paths";
import { generatePath } from "react-router-dom";
import { ActivityDefinitionType, ActivityFormType } from "./definitions";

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

export const NON_BASIC_SILV_BASE_CODES = new Set(['PL', 'DS']);

export const MAX_MULTISELECT_ITEMS = 5;

export const PROJECT_NUMBER_MAX_LEN = 10;
export const LICENSEE_ACTIVITY_ID_MAX_LEN = 30;
export const COMMENT_MAX_LEN = 2000;
export const AREA_MAX_INTEGER_DIGITS = 10;
export const AREA_MAX_DECIMALS = 1;
export const COST_MAX_INTEGER_DIGITS = 9;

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
};
