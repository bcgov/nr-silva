import { SortItemsOptions } from "@carbon/react/lib/components/MultiSelect/MultiSelectPropTypes";
import { CodeDescriptionDto } from "@/services/OpenApi";
import { PLACE_HOLDER, UNIQUE_CHARACTERS_UNICODE } from "@/constants";

interface MultiSelectEvent {
  selectedItems: CodeDescriptionDto[];
}

/**
 * Formats the CodeDescriptionDto to a string for display.
 * - Returns "code - description" if both exist
 * - Returns only code if description is null/undefined
 * - Returns only description if code is null/undefined
 * - Returns PLACE_HOLDER if both are missing or dto is null/undefined
 */
const codeDescriptionToDisplayText = (codeDescriptionDto?: CodeDescriptionDto | null): string => {
  if (!codeDescriptionDto) {
    return PLACE_HOLDER;
  }

  const { code, description } = codeDescriptionDto;

  if (code && description) {
    return `${code} - ${description}`;
  }

  if (code) {
    return code;
  }

  if (description) {
    return description;
  }

  return PLACE_HOLDER;
};

/**
 * Extracts the `code` field from an array of `CodeDescriptionDto` objects.
 *
 * @param {CodeDescriptionDto[]} arr - An array of objects containing `code` and `description` properties.
 * @returns {string[]} An array of extracted `code` strings.
 */
const extractCodesFromCodeDescriptionArr = (arr: (CodeDescriptionDto | null | undefined)[]): string[] => (
  arr.filter((item): item is CodeDescriptionDto => item != null && item.code != null).map((item) => item.code!)
);

/**
 * Formats a list of code descriptions as tooltip lines ("code - description") and a
 * bullet-separated code display text, skipping empty items.
 */
const formatCodeDescriptionList = (
  items: (CodeDescriptionDto | null | undefined)[],
): { tooltipDefinition: string[]; displayText: string } => {
  const validItems = items.filter(
    (item): item is CodeDescriptionDto => item != null && codeDescriptionToDisplayText(item) !== PLACE_HOLDER
  );

  const displayText = extractCodesFromCodeDescriptionArr(validItems)
    .filter((code) => code !== '')
    .join(` ${UNIQUE_CHARACTERS_UNICODE.BULLET} `);

  return {
    tooltipDefinition: validItems.map((item) => codeDescriptionToDisplayText(item)),
    displayText: displayText.length ? displayText : PLACE_HOLDER,
  };
};

interface SelectableCodeDescriptionDto extends CodeDescriptionDto {
  isSelectAll?: boolean;
}

/**
 * Filters a list of CodeDescriptionDto items based on the input value.
 *
 * @param {readonly (CodeDescriptionDto | undefined)[]} items - The list of items to filter.
 * @param {object} extra - Additional parameters including inputValue and itemToString function.
 * @returns {(CodeDescriptionDto | undefined)[]} The filtered list of items.
 */
const filterCodeDescriptionItems = (
  items: readonly (CodeDescriptionDto | undefined)[],
  { inputValue, itemToString }: { inputValue: string | null; itemToString: (item: CodeDescriptionDto | null | undefined) => string }
): (CodeDescriptionDto | undefined)[] => {
  if (!inputValue) return [...items];

  return items.filter((item) => {
    if (!item) return false;
    return itemToString(item).toLowerCase().includes(inputValue.toLowerCase());
  });
};

export {
  filterCodeDescriptionItems,
  codeDescriptionToDisplayText,
  extractCodesFromCodeDescriptionArr,
  formatCodeDescriptionList,
  type SelectableCodeDescriptionDto,
  type SortItemsOptions as SortOptions,
  type MultiSelectEvent
};
