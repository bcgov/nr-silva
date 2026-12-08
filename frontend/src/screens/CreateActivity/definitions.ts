import FormInputType from "@/types/FormInputType";
import { ActivitySpatialUploadResponseDto } from "@/services/OpenApi";

export type ActivityStatusValue = 'PLANNED' | 'COMPLETED';

/** What the activity is: chosen in the setup modal and carried in the wizard's query params. */
export type ActivityDefinitionType = {
  status: ActivityStatusValue;
  baseCode?: string;
  techniqueCode?: string;
  methodCode?: string;
  objectiveCodes: string[];
};

/** Fields entered in the wizard steps. */
export type ActivityFormType = {
  fundingSourceCodes?: FormInputType<string[]>;
  projectNumber?: FormInputType<string>;
  licenseeActivityId?: FormInputType<string>;
  comment?: FormInputType<string>;
  plannedDate?: FormInputType<string>;
  plannedArea?: FormInputType<string>;
  plannedCost?: FormInputType<string>;
  completionDate?: FormInputType<string>;
  treatedArea?: FormInputType<string>;
  actualCost?: FormInputType<string>;
  file?: FormInputType<File> & { validatedObj?: ActivitySpatialUploadResponseDto };
}
