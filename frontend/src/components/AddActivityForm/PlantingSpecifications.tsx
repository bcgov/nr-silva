import React, { useRef, useState } from "react";
import { Button, Column, Grid, Modal, Stack } from "@carbon/react";
import { Add } from "@carbon/icons-react";
import { useMutation } from "@tanstack/react-query";
import ModalHead from "@/components/Modals/ModalHead";
import API from "@/services/API";
import { ApiError, CreatePlantingStockDto } from "@/services/OpenApi";
import {
  ActivityDefinitionType,
  ActivityFormType,
  PlantingStockFormType,
  PlantingStockMethod,
  PlantingUnitFormType,
  ResolvedLotType,
} from "@/screens/CreateActivity/definitions";
import { createPlantingStock, createPlantingUnit } from "@/screens/CreateActivity/constants";
import {
  exceedsGrossArea,
  getApiErrorMessage,
  getLotInput,
  newPlantingKey,
  plantsTrees,
  updatePlantingStock,
  updatePlantingUnit,
} from "@/screens/CreateActivity/utils";
import PlantingUnitCard from "./PlantingUnitCard";

type UnitUpload = { unitKey: string; file: File };
type LotLookup = { unitKey: string; stockKey: string; method: PlantingStockMethod; input: string };
type PendingRemoval =
  | { type: 'unit'; unitKey: string }
  | { type: 'stock'; unitKey: string; stockKey: string; unitIndex: number };

const isUnauthorized = (error: unknown) => error instanceof ApiError && error.status === 401;

const lookUpLot = ({ method, input }: LotLookup): Promise<ResolvedLotType> => (
  method === CreatePlantingStockDto.method.SEEDLOT
    ? API.SparEndpointService.getLot(input)
    : API.SparEndpointService.getRequest(input)
);

const lookupErrorMessage = (error: unknown) => (
  error instanceof ApiError && error.status === 503
    ? 'SPAR is unavailable. Please try again later.'
    : getApiErrorMessage(error, 'The lot could not be found. Please try again.')
);

type PlantingSpecificationsProps = {
  openingId: number;
  definition: ActivityDefinitionType;
  form: ActivityFormType;
  setForm: React.Dispatch<React.SetStateAction<ActivityFormType>>;
  openingGrossArea?: number | null;
};

/** Planting units of a Planting activity, with their stocks looked up in SPAR and their optional maps. */
const PlantingSpecifications = ({
  openingId,
  definition,
  form,
  setForm,
  openingGrossArea,
}: PlantingSpecificationsProps) => {
  const units = form.plantingUnits ?? [];
  const plants = plantsTrees(definition);
  const [pendingRemoval, setPendingRemoval] = useState<PendingRemoval>();
  // Tracks synchronous in-flight lookups so blur+click or Enter+blur cannot send two SPAR calls for the same input.
  const inFlightLookupsRef = useRef(new Map<string, string>());
  // Tracks which pending map file had its planted area edited before validation finished.
  const editedAreaForFileRef = useRef(new Map<string, File>());

  const lookupSlotKey = (unitKey: string, stockKey: string) => `${unitKey}:${stockKey}`;
  const lookupRequestKey = (method: PlantingStockMethod, input: string) => `${method}:${input}`;

  const updateUnit = (unitKey: string, update: (unit: PlantingUnitFormType) => PlantingUnitFormType) =>
    setForm((prev) => updatePlantingUnit(prev, unitKey, update));

  const updateStock = (
    unitKey: string,
    stockKey: string,
    update: (stock: PlantingStockFormType) => PlantingStockFormType,
  ) => {
    setForm((prev) => updatePlantingStock(prev, unitKey, stockKey, (stock) => {
      const next = update(stock);
      if (next.lookup === undefined) {
        inFlightLookupsRef.current.delete(lookupSlotKey(unitKey, stockKey));
      }
      return next;
    }));
  };

  // Results are ignored for maps that were removed or replaced, and for units that no longer exist.
  const uploadMutation = useMutation({
    mutationFn: ({ file }: UnitUpload) => API.ActivityEndpointService.uploadUnitSpatial(openingId, { file }),
    onSuccess: (data, { unitKey, file }) => updateUnit(unitKey, (unit) => {
      if (unit.file.value !== file) return unit;
      const editedDuringUpload = editedAreaForFileRef.current.get(unitKey) === file;
      editedAreaForFileRef.current.delete(unitKey);
      const shouldApplyDefaultArea = !!data.geometryArea && !editedDuringUpload;
      return {
        ...unit,
        uploadError: undefined,
        file: { ...unit.file, validatedObj: data, isInvalid: false },
        // The map area is the default planted area unless the user edited it while uploading.
        plantedArea: shouldApplyDefaultArea
          ? {
            ...unit.plantedArea,
            value: String(data.geometryArea),
            isInvalid: exceedsGrossArea(String(data.geometryArea), openingGrossArea),
          }
          : unit.plantedArea,
        plantedAreaRevision: shouldApplyDefaultArea ? unit.plantedAreaRevision + 1 : unit.plantedAreaRevision,
      };
    }),
    onError: (error, { unitKey, file }) => {
      if (editedAreaForFileRef.current.get(unitKey) === file) {
        editedAreaForFileRef.current.delete(unitKey);
      }
      if (isUnauthorized(error)) return;
      updateUnit(unitKey, (unit) => (unit.file.value === file
        ? {
          ...unit,
          file: { ...unit.file, validatedObj: undefined, isInvalid: true },
          uploadError: getApiErrorMessage(error, 'File upload failed. Please try again.'),
        }
        : unit));
    },
  });

  // Results are ignored when the stock's method or input changed while SPAR was looked up.
  const isCurrentLookup = (stock: PlantingStockFormType, { method, input }: LotLookup) =>
    stock.method.value === method && stock.lookup?.input === input;

  const lookupMutation = useMutation({
    mutationFn: lookUpLot,
    onSuccess: (lot, variables) => updateStock(variables.unitKey, variables.stockKey, (stock) => (
      isCurrentLookup(stock, variables)
        ? {
          ...stock,
          lookup: { input: variables.input, status: 'found', lot },
          seedlotNumber: { ...stock.seedlotNumber, isInvalid: false },
          requestId: { ...stock.requestId, isInvalid: false },
        }
        : stock
    )),
    onError: (error, variables) => {
      if (isUnauthorized(error)) return;
      updateStock(variables.unitKey, variables.stockKey, (stock) => (
        isCurrentLookup(stock, variables)
          ? { ...stock, lookup: { input: variables.input, status: 'error', error: lookupErrorMessage(error) } }
          : stock
      ));
    },
    onSettled: (_data, _error, variables) => {
      const slot = lookupSlotKey(variables.unitKey, variables.stockKey);
      if (inFlightLookupsRef.current.get(slot) === lookupRequestKey(variables.method, variables.input)) {
        inFlightLookupsRef.current.delete(slot);
      }
    },
  });

  const handleLookUp = (unitKey: string, stock: PlantingStockFormType) => {
    const input = getLotInput(stock);
    const method = stock.method.value;
    if (!method || !input || (stock.lookup?.input === input && stock.lookup.status !== 'error')) return;
    const slot = lookupSlotKey(unitKey, stock.key);
    const requestKey = lookupRequestKey(method, input);
    if (inFlightLookupsRef.current.get(slot) === requestKey) return;
    inFlightLookupsRef.current.set(slot, requestKey);
    updateStock(unitKey, stock.key, (prev) => ({ ...prev, lookup: { input, status: 'loading' } }));
    lookupMutation.mutate({ unitKey, stockKey: stock.key, method, input });
  };

  const addUnit = () => setForm((prev) => ({
    ...prev,
    plantingUnits: [...(prev.plantingUnits ?? []), createPlantingUnit(newPlantingKey('unit'), newPlantingKey('stock'))],
  }));

  const removeUnit = (unitKey: string) => setForm((prev) => ({
    ...prev,
    plantingUnits: prev.plantingUnits?.filter((unit) => unit.key !== unitKey),
  }));

  const addStock = (unitKey: string) => updateUnit(unitKey, (unit) => ({
    ...unit,
    stocks: [...unit.stocks, createPlantingStock(newPlantingKey('stock'))],
  }));

  const removeStock = (unitKey: string, stockKey: string) => updateUnit(unitKey, (unit) => ({
    ...unit,
    stocks: unit.stocks.filter((stock) => stock.key !== stockKey),
  }));

  const confirmRemoval = () => {
    if (!pendingRemoval) return;
    if (pendingRemoval.type === 'unit') {
      removeUnit(pendingRemoval.unitKey);
    } else {
      removeStock(pendingRemoval.unitKey, pendingRemoval.stockKey);
    }
    setPendingRemoval(undefined);
  };

  return (
    <>
      {units.map((unit, unitIndex) => (
        <Column key={unit.key} sm={4} md={8} lg={16}>
          <PlantingUnitCard
            unit={unit}
            unitIndex={unitIndex}
            plants={plants}
            canRemove={units.length > 1}
            openingGrossArea={openingGrossArea}
            onChange={(update) => updateUnit(unit.key, update)}
            onStockChange={(stockKey, update) => updateStock(unit.key, stockKey, update)}
            onAddStock={() => addStock(unit.key)}
            onRemoveStock={(stockKey) => setPendingRemoval({ type: 'stock', unitKey: unit.key, stockKey, unitIndex })}
            onLookUp={(stock) => handleLookUp(unit.key, stock)}
            onFileAdded={(file) => {
              editedAreaForFileRef.current.delete(unit.key);
              uploadMutation.mutate({ unitKey: unit.key, file });
            }}
            onPlantedAreaEdit={() => {
              if (unit.file.value) {
                editedAreaForFileRef.current.set(unit.key, unit.file.value);
              }
            }}
            onRemove={() => setPendingRemoval({ type: 'unit', unitKey: unit.key })}
          />
        </Column>
      ))}
      <Column sm={4} md={8} lg={16}>
        <Button kind="tertiary" size="md" renderIcon={Add} onClick={addUnit}>
          Add planting unit
        </Button>
      </Column>

      <Modal
        passiveModal
        danger
        open={!!pendingRemoval}
        size="sm"
        preventCloseOnClickOutside
        className="default-modal planting-remove-modal"
        modalHeading={(
          <ModalHead
            title={
              pendingRemoval?.type === 'stock'
                ? 'Are you sure you want to remove this stock?'
                : 'Are you sure you want to remove this planting unit?'
            }
            helperTop={pendingRemoval?.type === 'stock' ? `Planting unit ${pendingRemoval.unitIndex + 1}` : undefined}
          />
        )}
        onRequestClose={() => setPendingRemoval(undefined)}
      >
        <Grid>
          <Column sm={4} md={8} lg={16}>
            <p className="planting-remove-modal-content">
              {pendingRemoval?.type === 'stock'
                ? "If you continue, this stock and the information you've filled in for it will be removed."
                : "If you continue, this planting unit and all the information you've filled in for it will be removed."}
            </p>
          </Column>
          <Column sm={4} md={8} lg={16}>
            <Stack orientation="horizontal" gap={2} className="default-equal-split-stack">
              <Button
                className="modal-button"
                kind="secondary"
                onClick={() => setPendingRemoval(undefined)}
              >
                Cancel
              </Button>
              <Button
                className="modal-button"
                kind="danger"
                onClick={confirmRemoval}
              >
                {pendingRemoval?.type === 'stock' ? 'Remove stock' : 'Remove planting unit'}
              </Button>
            </Stack>
          </Column>
        </Grid>
      </Modal>
    </>
  );
};

export default PlantingSpecifications;
