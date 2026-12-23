import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import AddActivityModal from '../../../components/Modals/AddActivityModal';
import API from '../../../services/API';
import { ActivityBaseOptionsDto } from '../../../services/OpenApi';

vi.mock('../../../services/API', () => ({
  default: {
    CodesEndpointService: {
      getSilvBaseCodes: vi.fn(() => Promise.resolve([
        { code: 'DN', description: 'Disturbance' },
        { code: 'PL', description: 'Planting' },
        { code: 'DS', description: 'Direct seeding' },
        { code: 'SU', description: 'Survey' },
        { code: 'SP', description: 'Site Preparation' },
      ])),
    },
    ActivityEndpointService: { getActivityOptions: vi.fn() },
  },
}));

const surveyOptions = {
  techniqueMethods: [{ technique: null, method: null }],
  objectives: [{ code: 'O1', description: 'Objective one' }],
  fundingSources: [],
} as unknown as ActivityBaseOptionsDto;

const sitePrepOptions = {
  techniqueMethods: [{ technique: { code: 'ME', description: 'Mechanical' }, method: { code: 'DISC', description: 'Disc trench' } }],
  objectives: [],
  fundingSources: [],
} as unknown as ActivityBaseOptionsDto;

const renderModal = (props: Partial<React.ComponentProps<typeof AddActivityModal>> = {}) => {
  const onSubmit = vi.fn();
  const onClose = vi.fn();
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <AddActivityModal open openingId={101} onClose={onClose} onSubmit={onSubmit} {...props} />
    </QueryClientProvider>
  );
  return { onSubmit, onClose };
};

const selectBase = async (name: RegExp) => {
  await userEvent.click(await screen.findByRole('combobox', { name: /Base/ }));
  await userEvent.click(await screen.findByRole('option', { name }));
};

describe('AddActivityModal', () => {
  beforeEach(() => {
    vi.mocked(API.ActivityEndpointService.getActivityOptions).mockImplementation((base) =>
      Promise.resolve(base === 'SU' ? surveyOptions : sitePrepOptions) as ReturnType<typeof API.ActivityEndpointService.getActivityOptions>);
  });

  it('offers basic bases and planting, but not direct seeding or disturbances', async () => {
    renderModal();
    await userEvent.click(await screen.findByRole('combobox', { name: /Base/ }));
    expect(screen.getByRole('option', { name: /SU - Survey/ })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: /SP - Site Preparation/ })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: /PL - Planting/ })).toBeInTheDocument();
    expect(screen.queryByRole('option', { name: /DS/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('option', { name: /DN/ })).not.toBeInTheDocument();
  });

  it('submits a survey without technique or method', async () => {
    const { onSubmit } = renderModal();
    await userEvent.click(screen.getByText('Completed'));
    await selectBase(/SU - Survey/);
    await waitFor(() => expect(screen.getByRole('button', { name: /Start activity/ })).toBeEnabled());
    await userEvent.click(screen.getByRole('button', { name: /Start activity/ }));
    expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({
      status: 'COMPLETED', baseCode: 'SU', techniqueCode: undefined, methodCode: undefined, objectiveCodes: [],
    }));
  });

  it('blocks submit when the base requires a technique', async () => {
    const { onSubmit } = renderModal();
    await selectBase(/SP - Site Preparation/);
    await waitFor(() => expect(screen.getByRole('button', { name: /Start activity/ })).toBeEnabled());
    await userEvent.click(screen.getByRole('button', { name: /Start activity/ }));
    expect(await screen.findByText('Select a technique')).toBeInTheDocument();
    expect(onSubmit).not.toHaveBeenCalled();
  });

  it('prefills from the initial definition and uses the custom submit text', async () => {
    const { onClose } = renderModal({
      initialDefinition: { status: 'PLANNED', baseCode: 'SU', objectiveCodes: [] },
      submitText: 'Update activity',
    });
    expect(await screen.findByRole('combobox', { name: /Base/ })).toHaveValue('SU - Survey');
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(onClose).toHaveBeenCalled();
    expect(screen.getByRole('button', { name: /Update activity/ })).toBeInTheDocument();
  });
});
