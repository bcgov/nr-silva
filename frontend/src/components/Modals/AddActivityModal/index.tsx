import { useEffect, useState } from "react";
import { Button, Column, ComboBox, DropdownSkeleton, Grid, InlineNotification, Modal, Stack } from "@carbon/react";
import { Add, EventSchedule, ListChecked } from "@carbon/icons-react";
import ModalHead from "@/components/Modals/ModalHead";
import RequiredLabel from "@/components/RequiredLabel";
import SelectableTile from "@/components/common/SelectableTile";
import CappedMultiSelect from "@/components/common/CappedMultiSelect";
import { useActivityOptions, useActivitySilvBaseCodes } from "@/hooks/useActivityCodes";
import { CodeDescriptionDto } from "@/services/OpenApi";
import { codeDescriptionToDisplayText } from "@/utils/multiSelectUtils";
import { ActivityDefinitionType, ActivityStatusValue } from "@/screens/CreateActivity/definitions";
import { DefaultActivityDefinition, MAX_MULTISELECT_ITEMS } from "@/screens/CreateActivity/constants";
import {
  ActivityDefinitionErrors,
  getMethodOptions,
  getTechniqueOptions,
  validateActivityDefinition,
} from "@/screens/CreateActivity/utils";

import './styles.scss';

type AddActivityModalProps = {
  open: boolean;
  openingId: number | string;
  initialDefinition?: Partial<ActivityDefinitionType>;
  submitText?: string;
  onClose: () => void;
  onSubmit: (definition: ActivityDefinitionType) => void;
};

const STATUS_TILES: { value: ActivityStatusValue; title: string; description: string; icon: React.ReactNode }[] = [
  {
    value: 'PLANNED',
    title: 'Planned',
    description: 'A silviculture treatment or survey scheduled for future execution',
    icon: <EventSchedule />,
  },
  {
    value: 'COMPLETED',
    title: 'Completed',
    description: 'A silviculture treatment or survey performed and reported',
    icon: <ListChecked />,
  },
];

const findByCode = (items: CodeDescriptionDto[], code?: string) => items.find((item) => item.code === code) ?? null;

/** Setup modal defining the activity's status, base, technique, method and objectives. */
const AddActivityModal = ({
  open,
  openingId,
  initialDefinition,
  submitText = 'Start activity',
  onClose,
  onSubmit,
}: AddActivityModalProps) => {
  const [definition, setDefinition] = useState<ActivityDefinitionType>(DefaultActivityDefinition);
  const [errors, setErrors] = useState<ActivityDefinitionErrors>({});

  useEffect(() => {
    if (!open) return;
    setDefinition({
      ...DefaultActivityDefinition,
      ...initialDefinition,
      status: initialDefinition?.status ?? DefaultActivityDefinition.status,
      objectiveCodes: initialDefinition?.objectiveCodes ?? [],
    });
    setErrors({});
    // Only reset when the modal opens; later prop changes must not wipe the user's edits.
  }, [open]);

  const baseCodesQuery = useActivitySilvBaseCodes();
  const optionsQuery = useActivityOptions(definition.baseCode);

  const baseCodes = baseCodesQuery.data ?? [];
  const combinations = optionsQuery.data?.techniqueMethods ?? [];
  const techniques = getTechniqueOptions(combinations);
  const methods = getMethodOptions(combinations, definition.techniqueCode);

  const update = (changes: Partial<ActivityDefinitionType>, clearedErrors: (keyof ActivityDefinitionErrors)[]) => {
    setDefinition((prev) => ({ ...prev, ...changes }));
    setErrors((prev) => {
      const next = { ...prev };
      clearedErrors.forEach((key) => delete next[key]);
      return next;
    });
  };

  const handleBaseChange = (baseCode?: string) => update(
    { baseCode, techniqueCode: undefined, methodCode: undefined, objectiveCodes: [] },
    ['baseCode', 'techniqueCode', 'methodCode', 'objectiveCodes'],
  );

  const handleTechniqueChange = (techniqueCode?: string) => {
    const keepMethod = getMethodOptions(combinations, techniqueCode).some((m) => m.code === definition.methodCode);
    update(
      { techniqueCode, methodCode: keepMethod ? definition.methodCode : undefined },
      ['techniqueCode', 'methodCode'],
    );
  };

  const handleSubmit = () => {
    const nextErrors = validateActivityDefinition(
      definition,
      optionsQuery.data,
      baseCodes.map((base) => base.code ?? ''),
    );
    setErrors(nextErrors);
    if (Object.keys(nextErrors).length === 0) {
      onSubmit(definition);
    }
  };

  const isOptionsPending = !!definition.baseCode && optionsQuery.isLoading;

  return (
    <Modal
      passiveModal
      open={open}
      size="sm"
      className="default-modal add-activity-modal"
      modalHeading={<ModalHead helperTop={`Opening ID ${openingId}`} title="Add activity" />}
      onRequestClose={onClose}
      preventCloseOnClickOutside
    >
      <Grid className="add-activity-modal-grid">
        <Column sm={4} md={8} lg={16}>
          <Stack gap={4}>
            <RequiredLabel id="activity-status-label">Select activity status</RequiredLabel>
            <Grid className="add-activity-modal-tile-grid" role="radiogroup" aria-labelledby="activity-status-label">
              {STATUS_TILES.map((tile) => (
                <Column key={tile.value} sm={4} md={4} lg={8}>
                  <SelectableTile
                    id={`activity-status-${tile.value.toLowerCase()}-tile`}
                    name="activity-status"
                    value={tile.value}
                    checked={definition.status === tile.value}
                    title={tile.title}
                    description={tile.description}
                    icon={tile.icon}
                    onChange={(status) => update({ status }, [])}
                  />
                </Column>
              ))}
            </Grid>
          </Stack>
        </Column>

        <Column sm={4} md={8} lg={16}>
          {baseCodesQuery.isLoading ? (
            <DropdownSkeleton />
          ) : (
            <ComboBox
              id="silv-base-code-dropdown"
              titleText={
                <RequiredLabel id="silv-base-code-label" htmlFor="silv-base-code-dropdown">
                  Base
                </RequiredLabel>
              }
              placeholder="Enter or choose an option"
              items={baseCodes}
              itemToString={(item) => (item ? codeDescriptionToDisplayText(item) : '')}
              selectedItem={findByCode(baseCodes, definition.baseCode)}
              onChange={({ selectedItem }) => handleBaseChange(selectedItem?.code ?? undefined)}
              invalid={!!errors.baseCode}
              invalidText={errors.baseCode}
            />
          )}
        </Column>

        <Column sm={4} md={4} lg={8}>
          <ComboBox
            id="silv-technique-dropdown"
            titleText="Technique"
            placeholder="Enter or choose an option"
            items={techniques}
            itemToString={(item) => (item ? codeDescriptionToDisplayText(item) : '')}
            selectedItem={findByCode(techniques, definition.techniqueCode)}
            onChange={({ selectedItem }) => handleTechniqueChange(selectedItem?.code ?? undefined)}
            disabled={!definition.baseCode || isOptionsPending || techniques.length === 0}
            invalid={!!errors.techniqueCode}
            invalidText={errors.techniqueCode}
          />
        </Column>

        <Column sm={4} md={4} lg={8}>
          <ComboBox
            id="silv-method-dropdown"
            titleText="Method"
            placeholder="Enter or choose an option"
            items={methods}
            itemToString={(item) => (item ? codeDescriptionToDisplayText(item) : '')}
            selectedItem={findByCode(methods, definition.methodCode)}
            onChange={({ selectedItem }) => update({ methodCode: selectedItem?.code ?? undefined }, ['methodCode'])}
            disabled={!definition.baseCode || isOptionsPending || methods.length === 0}
            invalid={!!errors.methodCode}
            invalidText={errors.methodCode}
          />
        </Column>

        <Column sm={4} md={8} lg={16}>
          <CappedMultiSelect
            id="activity-objective-codes-input"
            titleText="Objectives"
            items={optionsQuery.data?.objectives ?? []}
            selectedCodes={definition.objectiveCodes}
            maxItems={MAX_MULTISELECT_ITEMS}
            onChange={(objectiveCodes) => update({ objectiveCodes }, ['objectiveCodes'])}
            invalid={!!errors.objectiveCodes}
            invalidText={errors.objectiveCodes}
            showSkeleton={isOptionsPending}
            disabled={!definition.baseCode}
          />
        </Column>

        {optionsQuery.isError ? (
          <Column sm={4} md={8} lg={16}>
            <InlineNotification
              lowContrast
              hideCloseButton
              kind="error"
              title="Unable to load options"
              subtitle="Technique, method and objective options could not be loaded for this base. Please try again."
            />
          </Column>
        ) : null}

        <Column sm={4} md={8} lg={16}>
          <Stack orientation="horizontal" gap={2} className="default-equal-split-stack">
            <Button className="modal-button" kind="secondary" onClick={onClose}>
              Cancel
            </Button>
            <Button
              className="modal-button"
              kind="primary"
              renderIcon={Add}
              onClick={handleSubmit}
              disabled={isOptionsPending || optionsQuery.isError}
            >
              {submitText}
            </Button>
          </Stack>
        </Column>
      </Grid>
    </Modal>
  );
};

export default AddActivityModal;
