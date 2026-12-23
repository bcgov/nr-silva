import FormInputType from "@/types/FormInputType";
import { ActivitySpatialUploadResponseDto, CreatePlantingStockDto } from "@/services/OpenApi";

export type PlantingStockMethod = CreatePlantingStockDto.method;

export type SpatialFileInputType = FormInputType<File> & {
  validatedObj?: ActivitySpatialUploadResponseDto;
};

/** The lot and species a seedlot or request ID resolved to in SPAR. */
export type ResolvedLotType = {
  lotNumber: string;
  /** SEEDLOT or VEG_LOT. */
  lotType: string;
  speciesCode: string;
  speciesDescription: string;
};

/** SPAR lookup of the seedlot or request ID entered for a stock; `input` is the value that was looked up. */
export type LotLookupType = {
  input: string;
  status: 'loading' | 'found' | 'error';
  lot?: ResolvedLotType;
  error?: string;
};

export type PlantingStockFormType = {
  /** Stable React key; stocks have no ID until saved. */
  key: string;
  method: FormInputType<PlantingStockMethod>;
  seedlotNumber: FormInputType<string>;
  requestId: FormInputType<string>;
  lookup?: LotLookupType;
  numberPlanted: FormInputType<string>;
  numberBeyondTransferLimit: FormInputType<string>;
};

export type PlantingUnitFormType = {
  /** Stable React key; units have no ID until saved. */
  key: string;
  plantedArea: FormInputType<string>;
  /** Bumped when the map area is applied, so the uncontrolled planted area input shows it. */
  plantedAreaRevision: number;
  file: SpatialFileInputType;
  uploadError?: string;
  stocks: PlantingStockFormType[];
};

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
  file?: SpatialFileInputType;
  /** Planting (PL) only. */
  plantingUnits?: PlantingUnitFormType[];
}
