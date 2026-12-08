import { describe, it, expect } from 'vitest';
import { render, screen } from '@testing-library/react';
import StatusTextInput from '../../../components/common/StatusTextInput';

const renderInput = (props: Partial<React.ComponentProps<typeof StatusTextInput>> = {}) =>
  render(<StatusTextInput id="x" labelText="Area" defaultValue="1" {...props} />);

describe('StatusTextInput', () => {
  it('shows the read-only icon and locks the input', () => {
    renderInput({ status: 'readonly' });
    expect(screen.getByLabelText('Read only')).toBeInTheDocument();
    expect(screen.getByRole('textbox', { name: 'Area' })).toHaveAttribute('readonly');
  });

  it('shows a checkmark without locking the input when valid', () => {
    renderInput({ status: 'valid' });
    expect(screen.getByLabelText('Valid')).toBeInTheDocument();
    expect(screen.getByRole('textbox', { name: 'Area' })).not.toHaveAttribute('readonly');
  });

  it('shows a spinner and locks the input while loading', () => {
    const { container } = renderInput({ status: 'loading' });
    expect(container.querySelector('.status-text-input-icon--loading')).toBeInTheDocument();
    expect(screen.getByRole('textbox', { name: 'Area' })).toHaveAttribute('readonly');
  });

  it('hides the status icon when Carbon shows its invalid icon', () => {
    renderInput({ status: 'valid', invalid: true, invalidText: 'Bad' });
    expect(screen.queryByLabelText('Valid')).not.toBeInTheDocument();
    expect(screen.getByText('Bad')).toBeInTheDocument();
  });
});
