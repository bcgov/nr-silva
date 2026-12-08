import React from "react";
import CustomMultiSelect from "@/components/CustomMultiSelect";
import { CodeDescriptionDto } from "@/services/OpenApi";
import { codeDescriptionToDisplayText, extractCodesFromCodeDescriptionArr } from "@/utils/multiSelectUtils";
import { getMultiSelectPlaceholderHelper } from "@/utils/SearchUtils";

import './styles.scss';

type CappedMultiSelectProps = {
  id: string;
  titleText: React.ReactNode;
  items: CodeDescriptionDto[];
  selectedCodes: string[];
  maxItems: number;
  onChange: (codes: string[]) => void;
  invalid?: boolean;
  invalidText?: string;
  showSkeleton?: boolean;
  disabled?: boolean;
};

/** Code multiselect that refuses selections past `maxItems` and greys out the remaining options at the cap. */
const CappedMultiSelect = ({
  id,
  titleText,
  items,
  selectedCodes,
  maxItems,
  onChange,
  invalid,
  invalidText,
  showSkeleton,
  disabled,
}: CappedMultiSelectProps) => {
  const renderItem = (item: CodeDescriptionDto) => {
    const atCap = selectedCodes.length >= maxItems && !selectedCodes.includes(item.code ?? '');
    return (
      <span className={atCap ? 'capped-multiselect-item--disabled' : undefined}>
        {codeDescriptionToDisplayText(item)}
      </span>
    );
  };

  return (
    <CustomMultiSelect
      id={id}
      className="default-search-multi-select capped-multiselect"
      titleText={titleText}
      placeholder={getMultiSelectPlaceholderHelper(selectedCodes, `Choose up to ${maxItems} options`)}
      items={items}
      itemToString={(item) => codeDescriptionToDisplayText(item)}
      itemToElement={renderItem}
      selectedItems={items.filter((item) => selectedCodes.includes(item.code ?? ''))}
      onChange={({ selectedItems }: { selectedItems: CodeDescriptionDto[] }) => {
        if (selectedItems.length > maxItems) return;
        onChange(extractCodesFromCodeDescriptionArr(selectedItems));
      }}
      invalid={invalid}
      invalidText={invalidText}
      showSkeleton={showSkeleton}
      disabled={disabled}
    />
  );
};

export default CappedMultiSelect;
