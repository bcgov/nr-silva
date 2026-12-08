import React from "react";
import { RadioTile } from "@carbon/react";

import './styles.scss';

type SelectableTileProps<T extends string> = {
  id: string;
  name: string;
  value: T;
  checked: boolean;
  title: string;
  description?: string;
  icon?: React.ReactNode;
  disabled?: boolean;
  onChange: (value: T) => void;
};

/** Radio tile with an icon + title row and a description underneath. */
const SelectableTile = <T extends string>({
  id,
  name,
  value,
  checked,
  title,
  description,
  icon,
  disabled,
  onChange,
}: SelectableTileProps<T>) => (
  <RadioTile
    id={id}
    className="default-radio-tile selectable-tile"
    name={name}
    value={value}
    checked={checked}
    disabled={disabled}
    onChange={() => onChange(value)}
  >
    <span className="selectable-tile-title">
      {icon}
      <span>{title}</span>
    </span>
    {description ? <span className="selectable-tile-description">{description}</span> : null}
  </RadioTile>
);

export default SelectableTile;
