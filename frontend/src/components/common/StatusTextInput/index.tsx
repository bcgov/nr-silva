import React from "react";
import { InlineLoading, TextInput } from "@carbon/react";
import { CheckmarkFilled, EditOff } from "@carbon/icons-react";

import './styles.scss';

export type TextInputStatus = 'readonly' | 'valid' | 'loading';

type StatusTextInputProps = React.ComponentProps<typeof TextInput> & {
  status?: TextInputStatus;
};

const STATUS_ICONS: Record<TextInputStatus, React.ReactNode> = {
  readonly: <EditOff className="status-text-input-icon--readonly" aria-label="Read only" />,
  valid: <CheckmarkFilled className="status-text-input-icon--valid" aria-label="Valid" />,
  loading: <InlineLoading className="status-text-input-icon--loading" />,
};

/** TextInput with a trailing status icon. Readonly and loading also lock the input. */
const StatusTextInput = React.forwardRef<HTMLInputElement, StatusTextInputProps>(
  ({ status, className, readOnly, invalid, warn, ...rest }, ref) => {
    // Carbon shows its own icon for invalid/warn in the same spot.
    const icon = status && !invalid && !warn ? STATUS_ICONS[status] : undefined;

    return (
      <TextInput
        ref={ref}
        className={['status-text-input', className].filter(Boolean).join(' ')}
        readOnly={readOnly || status === 'readonly' || status === 'loading'}
        invalid={invalid}
        warn={warn}
        decorator={icon}
        {...rest}
      />
    );
  }
);

StatusTextInput.displayName = 'StatusTextInput';

export default StatusTextInput;
