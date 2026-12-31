import React, { useEffect, useState } from "react";
import { Button, Column, Grid, Layer, TextInput } from "@carbon/react";
import { Add, ChevronDown, ChevronUp, MapBoundaryVegetation, TrashCan } from "@carbon/icons-react";
import RequiredLabel from "@/components/RequiredLabel";
import SpatialFileUploader from "@/components/common/SpatialFileUploader";
import StatusTextInput from "@/components/common/StatusTextInput";
import { enforceDecimalInputOnKeyDown, enforceDecimalInputOnPaste } from "@/utils/InputUtils";
import { PlantingStockFormType, PlantingUnitFormType } from "@/screens/CreateActivity/definitions";
import { AREA_MAX_DECIMALS, AREA_MAX_INTEGER_DIGITS } from "@/screens/CreateActivity/constants";
import {
  exceedsGrossArea,
  findDuplicateLotStock,
  getTotalPlanted,
  plantingFieldId,
  plantingUnitElementId,
  plantingUnitHasError,
} from "@/screens/CreateActivity/utils";
import PlantingStockCard from "./PlantingStockCard";

type PlantingUnitCardProps = {
  unit: PlantingUnitFormType;
  unitIndex: number;
  plants: boolean;
  canRemove: boolean;
  openingGrossArea?: number | null;
  onChange: (update: (unit: PlantingUnitFormType) => PlantingUnitFormType) => void;
  onStockChange: (stockKey: string, update: (stock: PlantingStockFormType) => PlantingStockFormType) => void;
  onAddStock: () => void;
  onRemoveStock: (stockKey: string) => void;
  onLookUp: (stock: PlantingStockFormType) => void;
  onFileAdded: (file: File) => void;
  onPlantedAreaEdit?: () => void;
  onRemove: () => void;
};

/** A collapsible planting unit with its stocks, optional map and planted area. */
const PlantingUnitCard = ({
  unit,
  unitIndex,
  plants,
  canRemove,
  openingGrossArea,
  onChange,
  onStockChange,
  onAddStock,
  onRemoveStock,
  onLookUp,
  onFileAdded,
  onPlantedAreaEdit,
  onRemove,
}: PlantingUnitCardProps) => {
  const [isExpanded, setIsExpanded] = useState(true);
  const hasError = plantingUnitHasError(unit);
  const title = `Planting unit ${unitIndex + 1}`;
  const plantedAreaId = plantingFieldId(unitIndex, 'plantedArea');
  const validated = unit.file.validatedObj;
  // A 401 settles the upload before the token refresh retries it, so an unresolved file still counts as uploading.
  const isUploading = !!unit.file.value && !validated && !unit.file.isInvalid && !unit.uploadError;

  // Errors are reported on the unit card, so a collapsed unit opens to show them.
  // Include `unit` so repeated validation failures (which produce a new unit object) reopen it too.
  useEffect(() => {
    if (hasError) setIsExpanded(true);
  }, [hasError, unit]);

  const setFile = (value: File | undefined, isInvalid: boolean) => onChange((prev) => ({
    ...prev,
    file: { ...prev.file, value, validatedObj: undefined, isInvalid },
    uploadError: undefined,
  }));

  const syncPlantedArea = (rawValue: string) => {
    onPlantedAreaEdit?.();
    const value = rawValue || undefined;
    onChange((prev) => ({
      ...prev,
      plantedArea: { ...prev.plantedArea, value, isInvalid: false },
    }));
  };

  const plantedAreaInvalidText = () => {
    const value = unit.plantedArea.value;
    if (!value) return 'Enter the planted area';
    if (exceedsGrossArea(value, openingGrossArea)) {
      return `Must not exceed the opening gross area of ${openingGrossArea} ha`;
    }
    return 'Must be greater than 0';
  };

  return (
    <div className="planting-unit-card" id={plantingUnitElementId(unitIndex)}>
      <div className="planting-unit-header">
        <div className="planting-unit-heading">
          <h3 className="planting-unit-title">
            <MapBoundaryVegetation />
            {title}
          </h3>
          <p className="planting-unit-subtitle">{`Total planted: ${getTotalPlanted(unit)}`}</p>
        </div>
        <div className="planting-unit-actions">
          {canRemove && !isExpanded ? (
            <Button
              kind="danger--tertiary"
              size="sm"
              hasIconOnly
              renderIcon={TrashCan}
              iconDescription={`Remove ${title.toLowerCase()}`}
              tooltipPosition="left"
              onClick={onRemove}
            />
          ) : null}
          <Button
            kind="ghost"
            size="sm"
            hasIconOnly
            renderIcon={isExpanded ? ChevronUp : ChevronDown}
            iconDescription={`${isExpanded ? 'Collapse' : 'Expand'} ${title.toLowerCase()}`}
            tooltipPosition="left"
            aria-expanded={isExpanded}
            onClick={() => setIsExpanded((prev) => !prev)}
          />
        </div>
      </div>

      {isExpanded ? (
        <Grid className="planting-unit-body">
          {unit.stocks.map((stock, stockIndex) => (
            <Column key={stock.key} sm={4} md={8} lg={16}>
              <PlantingStockCard
                stock={stock}
                unitIndex={unitIndex}
                stockIndex={stockIndex}
                plants={plants}
                duplicateOf={findDuplicateLotStock(unit, stockIndex)}
                canRemove={unit.stocks.length > 1}
                onChange={(update) => onStockChange(stock.key, update)}
                onLookUp={() => onLookUp(stock)}
                onRemove={() => onRemoveStock(stock.key)}
              />
            </Column>
          ))}

          <Column sm={4} md={8} lg={16}>
            <Button kind="ghost" size="sm" renderIcon={Add} onClick={onAddStock}>
              Add planting stock
            </Button>
          </Column>

          {/* Layer gives the inputs on the gray unit card Carbon's next field color, so they stay visible. */}
          <Column sm={4} md={8} lg={16}>
            <Layer>
              <SpatialFileUploader
                id={plantingFieldId(unitIndex, 'file')}
                label="Upload activity map"
                infoMessage="Add an activity map to capture more details and compare it with the opening map."
                file={unit.file}
                onFileChange={setFile}
                onFileAdded={onFileAdded}
                isUploading={isUploading}
                uploadError={unit.uploadError}
                onUploadErrorDismiss={() => onChange((prev) => ({ ...prev, uploadError: undefined }))}
                invalidFileMessage="Remove or replace the invalid activity map"
                geojson={validated?.geoJson as GeoJSON.FeatureCollection ?? null}
                openingGeojson={validated?.openingGeoJson as GeoJSON.FeatureCollection ?? null}
                mapType="activity"
              />
            </Layer>
          </Column>

          {validated ? (
            <Column sm={4} md={4} lg={8}>
              <Layer>
                <StatusTextInput
                  id={plantingFieldId(unitIndex, 'mapArea')}
                  labelText="Activity map area (ha)"
                  value={validated.geometryArea ?? ''}
                  helperText="Calculated from the uploaded activity map"
                  status="readonly"
                />
              </Layer>
            </Column>
          ) : null}
          <Column sm={4} md={4} lg={8}>
            <Layer>
              {/* Uncontrolled so the paste guard can rewrite the value; the key remounts it when the map area is applied. */}
              <TextInput
                key={`${unit.key}-planted-area-${unit.plantedAreaRevision}`}
                id={plantedAreaId}
                labelText={<RequiredLabel htmlFor={plantedAreaId}>Planted area (ha)</RequiredLabel>}
                defaultValue={unit.plantedArea.value ?? ''}
                inputMode="decimal"
                invalid={unit.plantedArea.isInvalid}
                invalidText={plantedAreaInvalidText()}
                onKeyDown={(e) => enforceDecimalInputOnKeyDown(e, AREA_MAX_INTEGER_DIGITS, AREA_MAX_DECIMALS)}
                onPaste={(e) => {
                  enforceDecimalInputOnPaste(e.currentTarget, e, AREA_MAX_INTEGER_DIGITS, AREA_MAX_DECIMALS);
                  syncPlantedArea(e.currentTarget.value);
                }}
                onChange={(e) => syncPlantedArea(e.target.value)}
                onBlur={(e) => {
                  const value = e.target.value || undefined;
                  onChange((prev) => ({
                    ...prev,
                    plantedArea: { ...prev.plantedArea, value, isInvalid: exceedsGrossArea(value, openingGrossArea) },
                  }));
                }}
              />
            </Layer>
          </Column>

          {canRemove ? (
            <Column sm={4} md={8} lg={16}>
              <Button
                kind="danger--tertiary"
                size="sm"
                renderIcon={TrashCan}
                aria-label={`Remove ${title.toLowerCase()}`}
                onClick={onRemove}
              >
                Remove planting unit
              </Button>
            </Column>
          ) : null}
        </Grid>
      ) : null}
    </div>
  );
};

export default PlantingUnitCard;
