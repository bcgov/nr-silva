import React from "react";
import { Button, Column, Grid, TextInput } from "@carbon/react";
import { Report, Search, Sprout, TrashCan } from "@carbon/icons-react";
import RequiredLabel from "@/components/RequiredLabel";
import SelectableTile from "@/components/common/SelectableTile";
import StatusTextInput from "@/components/common/StatusTextInput";
import { CreatePlantingStockDto } from "@/services/OpenApi";
import { enforceDecimalInputOnKeyDown, enforceDecimalInputOnPaste } from "@/utils/InputUtils";
import { PlantingStockFormType, PlantingStockMethod } from "@/screens/CreateActivity/definitions";
import { NUMBER_PLANTED_MAX_DIGITS } from "@/screens/CreateActivity/constants";
import { plantingFieldId } from "@/screens/CreateActivity/utils";

const SEEDLOT = CreatePlantingStockDto.method.SEEDLOT;
const REQUEST_ID = CreatePlantingStockDto.method.REQUEST_ID;

const METHOD_TILES: { value: PlantingStockMethod; title: string; description: string; icon: React.ReactNode }[] = [
  {
    value: SEEDLOT,
    title: 'Seedlot',
    description: 'Apply a seedlot number to retrieve its species',
    icon: <Sprout />,
  },
  {
    value: REQUEST_ID,
    title: 'Request ID',
    description: 'Apply a request ID to retrieve its species',
    icon: <Report />,
  },
];

type NumberField = 'numberPlanted' | 'numberBeyondTransferLimit';

type PlantingStockCardProps = {
  stock: PlantingStockFormType;
  unitIndex: number;
  stockIndex: number;
  plants: boolean;
  /** Position of an earlier stock of the unit with the same lot, or -1. */
  duplicateOf: number;
  canRemove: boolean;
  onChange: (update: (stock: PlantingStockFormType) => PlantingStockFormType) => void;
  onLookUp: () => void;
  onRemove: () => void;
};

/** One planting stock: how its lot is identified, the lot and species found in SPAR, and the numbers planted. */
const PlantingStockCard = ({
  stock,
  unitIndex,
  stockIndex,
  plants,
  duplicateOf,
  canRemove,
  onChange,
  onLookUp,
  onRemove,
}: PlantingStockCardProps) => {
  const fieldId = (field: string) => plantingFieldId(unitIndex, field, stockIndex);
  const method = stock.method.value;
  const isSeedlot = method === SEEDLOT;
  const lotField = isSeedlot ? 'seedlotNumber' : 'requestId';
  const lotInput = stock[lotField];
  const { lookup } = stock;
  const isLoading = lookup?.status === 'loading';
  const lot = lookup?.status === 'found' ? lookup.lot : undefined;
  const lotLabel = isSeedlot ? 'Seedlot' : 'Request ID';
  const retrievedFrom = isSeedlot ? 'Retrieved based on the seedlot' : 'Retrieved based on the request ID';

  const lotInvalidText = (): React.ReactNode => {
    if (lookup?.status === 'error') {
      return (
        <span className="planting-stock-lookup-error">
          {`${lookup.error} `}
          <button type="button" className="planting-stock-retry-link" onClick={onLookUp}>
            Retry verification
          </button>
        </span>
      );
    }
    if (duplicateOf >= 0) return `This lot is already used by stock ${duplicateOf + 1} of this planting unit`;
    if (!lotInput.value?.trim()) return `Enter the ${isSeedlot ? 'seedlot' : 'request ID'}`;
    return `Search the ${isSeedlot ? 'seedlot' : 'request ID'} to retrieve its species`;
  };

  const numberPlantedInvalidText = () => {
    const value = stock.numberPlanted.value;
    if (!value) return 'Enter the number planted';
    if (plants && Number(value) === 0) return 'Must be greater than 0';
    return 'Must be a whole number';
  };

  const handleMethodChange = (value: PlantingStockMethod) => onChange((prev) => ({
    ...prev,
    method: { ...prev.method, value, isInvalid: false },
    seedlotNumber: { ...prev.seedlotNumber, isInvalid: false },
    requestId: { ...prev.requestId, isInvalid: false },
    lookup: undefined,
  }));

  const handleLotChange = (value: string) => onChange((prev) => ({
    ...prev,
    [lotField]: { ...prev[lotField], value: value || undefined, isInvalid: false },
    lookup: undefined,
  }));

  /** Whole-number inputs stay uncontrolled so the paste guard can rewrite the value; state also syncs on change so totals update live. */
  const renderNumberInput = (field: NumberField, label: React.ReactNode, invalidText: string) => {
    const syncValue = (rawValue: string) => {
      const value = rawValue || undefined;
      onChange((prev) => ({ ...prev, [field]: { ...prev[field], value, isInvalid: false } }));
    };

    return (
      <TextInput
        id={fieldId(field)}
        labelText={label}
        defaultValue={stock[field].value ?? ''}
        inputMode="numeric"
        invalid={stock[field].isInvalid}
        invalidText={invalidText}
        onKeyDown={(e) => enforceDecimalInputOnKeyDown(e, NUMBER_PLANTED_MAX_DIGITS, 0)}
        onPaste={(e) => enforceDecimalInputOnPaste(e.currentTarget, e, NUMBER_PLANTED_MAX_DIGITS, 0)}
        onChange={(e) => syncValue(e.target.value)}
        onBlur={(e) => syncValue(e.target.value)}
      />
    );
  };

  const speciesInput = (
    <StatusTextInput
      id={fieldId('species')}
      labelText={<RequiredLabel htmlFor={fieldId('species')}>Species</RequiredLabel>}
      value={lot ? `${lot.speciesCode} - ${lot.speciesDescription}` : ''}
      placeholder={isLoading ? `Loading species from ${isSeedlot ? 'seedlot' : 'request ID'}...` : undefined}
      helperText={retrievedFrom}
      status={isLoading ? 'loading' : 'readonly'}
    />
  );

  return (
    <div className="planting-stock-card" id={fieldId('card')}>
      <Grid className="planting-stock-grid">
        <Column sm={4} md={8} lg={16} className="planting-stock-header">
          <h4 className="planting-stock-title">{`Stock ${stockIndex + 1}`}</h4>
          {canRemove ? (
            <Button
              kind="danger--tertiary"
              size="sm"
              hasIconOnly
              renderIcon={TrashCan}
              iconDescription={`Remove stock ${stockIndex + 1}`}
              tooltipPosition="left"
              onClick={onRemove}
            />
          ) : null}
        </Column>

        <Column sm={4} md={8} lg={16}>
          <RequiredLabel id={fieldId('method-label')}>Species identification method</RequiredLabel>
          <div className="planting-stock-method-grid" role="radiogroup" aria-labelledby={fieldId('method-label')}>
            {METHOD_TILES.map((tile) => (
              <SelectableTile
                key={tile.value}
                id={fieldId(`method-${tile.value.toLowerCase()}`)}
                name={fieldId('method')}
                value={tile.value}
                checked={method === tile.value}
                title={tile.title}
                description={tile.description}
                icon={tile.icon}
                onChange={handleMethodChange}
              />
            ))}
          </div>
          {stock.method.isInvalid ? (
            <p className="planting-stock-error">Select a species identification method</p>
          ) : null}
        </Column>

        {method ? (
          <>
            <Column sm={4} md={isSeedlot ? 4 : 8} lg={isSeedlot ? 8 : 6}>
              <div className="planting-stock-lot">
                <StatusTextInput
                  id={fieldId(lotField)}
                  labelText={<RequiredLabel htmlFor={fieldId(lotField)}>{lotLabel}</RequiredLabel>}
                  value={lotInput.value ?? ''}
                  status={lot ? 'valid' : undefined}
                  invalid={lotInput.isInvalid || lookup?.status === 'error' || duplicateOf >= 0}
                  invalidText={lotInvalidText()}
                  onChange={(e) => handleLotChange(e.target.value)}
                  onBlur={onLookUp}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter') onLookUp();
                  }}
                />
                <Button
                  kind={isLoading ? 'primary' : 'tertiary'}
                  size="md"
                  hasIconOnly
                  renderIcon={Search}
                  iconDescription={`Search ${lotLabel.toLowerCase()}`}
                  disabled={isLoading}
                  onClick={onLookUp}
                />
              </div>
            </Column>
            {isSeedlot ? null : (
              <Column sm={4} md={4} lg={5}>
                <StatusTextInput
                  id={fieldId('lot')}
                  labelText={<RequiredLabel htmlFor={fieldId('lot')}>Seedlot</RequiredLabel>}
                  value={lot?.lotNumber ?? ''}
                  placeholder={isLoading ? 'Loading seedlot from request ID...' : undefined}
                  helperText={retrievedFrom}
                  status={isLoading ? 'loading' : 'readonly'}
                />
              </Column>
            )}
            <Column sm={4} md={4} lg={isSeedlot ? 8 : 5}>
              {speciesInput}
            </Column>

            <Column sm={4} md={4} lg={8}>
              {renderNumberInput(
                'numberPlanted',
                <RequiredLabel htmlFor={fieldId('numberPlanted')}>Number planted</RequiredLabel>,
                numberPlantedInvalidText(),
              )}
            </Column>
            <Column sm={4} md={4} lg={8}>
              {renderNumberInput(
                'numberBeyondTransferLimit',
                'Number beyond transfer limit',
                stock.numberBeyondTransferLimit.value && /^\d+$/.test(stock.numberBeyondTransferLimit.value)
                  ? 'Must not exceed the number planted'
                  : 'Must be a whole number',
              )}
            </Column>
          </>
        ) : null}
      </Grid>
    </div>
  );
};

export default PlantingStockCard;
