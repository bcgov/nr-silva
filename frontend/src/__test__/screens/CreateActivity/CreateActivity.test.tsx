import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { DateTime } from 'luxon';
import CreateActivity from '../../../screens/CreateActivity';
import { ActivityDefinitionType, ActivityFormType, PlantingUnitFormType } from '../../../screens/CreateActivity/definitions';
import { createPlantingUnit } from '../../../screens/CreateActivity/constants';
import API from '../../../services/API';
import { ApiError, CreatePlantingStockDto } from '../../../services/OpenApi';
import { showToast } from '../../../utils/Toast';

const mockNavigate = vi.fn();

vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');
  return {
    ...actual,
    useNavigate: () => mockNavigate,
    useParams: () => ({ openingId: '123' }),
    useBlocker: () => ({ state: 'unblocked', proceed: vi.fn(), reset: vi.fn() }),
  };
});

vi.mock('../../../services/API', () => ({
  default: {
    OpeningEndpointService: { getOpeningTombstone: vi.fn(() => Promise.resolve({ tombstone: { fileId: 'F1', cutBlockID: 'C1' } })) },
    CodesEndpointService: {
      getSilvBaseCodes: vi.fn(() => Promise.resolve([
        { code: 'PL', description: 'Planting' },
        { code: 'DS', description: 'Direct seeding' },
        { code: 'SU', description: 'Survey' },
        { code: 'SP', description: 'Site Preparation' },
      ])),
    },
    ActivityEndpointService: {
      getActivityOptions: vi.fn(() => Promise.resolve({
        techniqueMethods: [{ technique: null, method: null }],
        objectives: [],
        fundingSources: [{ code: 'VG', description: 'Vote general' }],
      })),
      uploadActivitySpatial: vi.fn(),
      createActivity: vi.fn(),
    },
  },
}));

vi.mock('../../../utils/Toast', () => ({ showToast: { success: vi.fn(), error: vi.fn() } }));
vi.mock('../../../utils/InputUtils', async () => {
  const actual = await vi.importActual<typeof import('../../../utils/InputUtils')>('../../../utils/InputUtils');
  return { ...actual, scrollToSection: vi.fn() };
});

type FormMockProps = {
  step: number;
  definition: ActivityDefinitionType;
  form: ActivityFormType;
  setForm: React.Dispatch<React.SetStateAction<ActivityFormType>>;
  showRequiredError?: boolean;
  onEditDefinition: () => void;
  onFileAdded: (file: File) => void;
  isUploading: boolean;
};

const mockFile = new File(['{}'], 'activity.geojson');
const mockUnitFile = new File(['{}'], 'unit.geojson');

/** A complete planting unit with a validated map and a seedlot found in SPAR. */
const plantingUnit = (lookupStatus: 'found' | 'loading' = 'found'): PlantingUnitFormType => {
  const unit = createPlantingUnit('unit-1', 'stock-1');
  return {
    ...unit,
    plantedArea: { value: '4.5' },
    file: { value: mockUnitFile, validatedObj: { geometryArea: 4.5, geoJson: {} } },
    stocks: [{
      ...unit.stocks[0]!,
      method: { value: CreatePlantingStockDto.method.SEEDLOT },
      seedlotNumber: { value: '63155' },
      lookup: lookupStatus === 'found'
        ? { input: '63155', status: 'found', lot: { lotNumber: '63155', lotType: 'SEEDLOT', speciesCode: 'AC', speciesDescription: 'Poplar' } }
        : { input: '63155', status: 'loading' },
      numberPlanted: { value: '20' },
    }],
  } as PlantingUnitFormType;
};
const tomorrow = DateTime.now().plus({ days: 1 }).toFormat('yyyy-MM-dd');

vi.mock('../../../components/AddActivityForm', () => ({
  ActivityDefinitionCard: ({ definition }: { definition: ActivityDefinitionType }) => (
    <div data-testid="definition">{`${definition.status}:${definition.baseCode}`}</div>
  ),
  default: ({ step, form, setForm, showRequiredError, onEditDefinition, onFileAdded, isUploading }: FormMockProps) => (
    <div>
      <span data-testid="step">{step}</span>
      <span data-testid="required-error">{String(Boolean(showRequiredError))}</span>
      <span data-testid="funding-invalid">{String(Boolean(form.fundingSourceCodes?.isInvalid))}</span>
      <button
        onClick={() => setForm((f) => ({
          ...f,
          fundingSourceCodes: { ...f.fundingSourceCodes, value: ['VG'] },
          plannedDate: { ...f.plannedDate, value: tomorrow },
          plannedArea: { ...f.plannedArea, value: '2' },
        }))}
      >
        fill-valid
      </button>
      <button onClick={() => setForm((f) => ({ ...f, plantingUnits: [plantingUnit()] }))}>fill-planting</button>
      <button onClick={() => setForm((f) => ({ ...f, plantingUnits: [plantingUnit('loading')] }))}>start-lookup</button>
      <button onClick={onEditDefinition}>edit-definition</button>
      <span data-testid="uploading">{String(isUploading)}</span>
      <button
        onClick={() => {
          setForm((f) => ({ ...f, file: { ...f.file, value: mockFile } }));
          onFileAdded(mockFile);
        }}
      >
        add-file
      </button>
    </div>
  ),
}));

vi.mock('../../../components/Modals/AddActivityModal', () => ({
  default: ({ open, submitText = 'Start activity', onSubmit, onClose }: {
    open: boolean; submitText?: string; onSubmit: (d: ActivityDefinitionType) => void; onClose: () => void;
  }) => (open ? (
    <div data-testid={`modal-${submitText}`}>
      <button onClick={() => onSubmit({ status: 'PLANNED', baseCode: 'SU', objectiveCodes: [] })}>{`${submitText}-SU`}</button>
      <button onClick={() => onSubmit({ status: 'PLANNED', baseCode: 'SP', objectiveCodes: [] })}>{`${submitText}-SP`}</button>
      <button onClick={() => onSubmit({ status: 'PLANNED', baseCode: 'PL', objectiveCodes: [] })}>{`${submitText}-PL`}</button>
      <button onClick={onClose}>close-modal</button>
    </div>
  ) : null),
}));

const renderScreen = (search = '') => render(
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <MemoryRouter initialEntries={[`/openings/123/create-activity${search}`]}>
      <CreateActivity />
    </MemoryRouter>
  </QueryClientProvider>
);

describe('CreateActivity', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('shows the setup modal when the definition params are missing, then starts the wizard', async () => {
    renderScreen();
    await userEvent.click(await screen.findByText('Start activity-SU'));
    expect(await screen.findByTestId('definition')).toHaveTextContent('PLANNED:SU');
    expect(screen.getByTestId('step')).toHaveTextContent('0');
  });

  it('shows the setup modal for a base that cannot be created yet and leaves on close', async () => {
    renderScreen('?status=PLANNED&base=DS');
    await userEvent.click(await screen.findByText('close-modal'));
    expect(mockNavigate).toHaveBeenCalledWith('/openings/123?tab=activities');
    expect(screen.queryByTestId('step')).not.toBeInTheDocument();
  });

  it('does not advance while the current step has invalid fields', async () => {
    renderScreen('?status=PLANNED&base=SU');
    await userEvent.click(await screen.findByRole('button', { name: 'Next' }));
    expect(screen.getByTestId('step')).toHaveTextContent('0');
    expect(screen.getByTestId('required-error')).toHaveTextContent('true');
    expect(screen.getByTestId('funding-invalid')).toHaveTextContent('true');

    await userEvent.click(screen.getByText('fill-valid'));
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(screen.getByTestId('step')).toHaveTextContent('1');
  });

  it('creates the activity from the review step and deep links to it', async () => {
    vi.mocked(API.ActivityEndpointService.createActivity).mockResolvedValue({ activityId: 9 } as Awaited<ReturnType<typeof API.ActivityEndpointService.createActivity>>);
    renderScreen('?status=PLANNED&base=SU');
    await userEvent.click(await screen.findByText('fill-valid'));
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    await userEvent.click(screen.getByRole('button', { name: 'Back' }));
    expect(screen.getByTestId('step')).toHaveTextContent('1');
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    await userEvent.click(screen.getByRole('button', { name: 'Add activity' }));

    await waitFor(() => expect(API.ActivityEndpointService.createActivity).toHaveBeenCalledWith(123, {
      data: expect.objectContaining({ status: 'PLANNED', baseCode: 'SU', fundingSourceCodes: ['VG'], plannedArea: 2 }),
      file: undefined,
      unitFiles: [],
    }));
    await waitFor(() => expect(mockNavigate).toHaveBeenCalledWith('/openings/123?tab=activities&activityId=9'));
    expect(showToast.success).toHaveBeenCalledWith('Activity 9 created');
  });

  it('creates a planting activity with its units and their maps', async () => {
    vi.mocked(API.ActivityEndpointService.createActivity).mockResolvedValue({ activityId: 10 } as Awaited<ReturnType<typeof API.ActivityEndpointService.createActivity>>);
    renderScreen('?status=PLANNED&base=PL');
    await userEvent.click(await screen.findByText('fill-valid'));
    await userEvent.click(screen.getByText('fill-planting'));
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    await userEvent.click(screen.getByRole('button', { name: 'Add activity' }));

    await waitFor(() => expect(API.ActivityEndpointService.createActivity).toHaveBeenCalledWith(123, {
      data: expect.objectContaining({
        baseCode: 'PL',
        plantingUnits: [{
          plantedArea: 4.5,
          fileIndex: 0,
          stocks: [{
            method: 'SEEDLOT', seedlotNumber: '63155', requestId: undefined, numberPlanted: 20, numberBeyondTransferLimit: undefined,
          }],
        }],
      }),
      file: undefined,
      unitFiles: [mockUnitFile],
    }));
    await waitFor(() => expect(mockNavigate).toHaveBeenCalledWith('/openings/123?tab=activities&activityId=10'));
  });

  it('does not leave the planting step while a planting unit is invalid', async () => {
    renderScreen('?status=PLANNED&base=PL');
    await userEvent.click(await screen.findByText('fill-valid'));
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(screen.getByTestId('step')).toHaveTextContent('1');

    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(screen.getByTestId('step')).toHaveTextContent('1');
    expect(screen.getByTestId('required-error')).toHaveTextContent('true');
  });

  it('waits for SPAR lookups before moving on', async () => {
    renderScreen('?status=PLANNED&base=PL');
    await userEvent.click(await screen.findByText('start-lookup'));
    expect(screen.getByTestId('uploading')).toHaveTextContent('true');
    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled();
  });

  it('asks before clearing entered data when the base changes', async () => {
    renderScreen('?status=PLANNED&base=SU');
    await userEvent.click(await screen.findByText('fill-valid'));
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    await userEvent.click(screen.getByText('edit-definition'));
    await userEvent.click(screen.getByText('Update activity-SP'));

    expect(await screen.findByText('Change activity definition?')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Proceed' }));
    expect(await screen.findByTestId('definition')).toHaveTextContent('PLANNED:SP');
    expect(screen.getByTestId('step')).toHaveTextContent('0');
  });

  it('keeps the upload loading while a 401 upload waits for the token refresh retry', async () => {
    vi.mocked(API.ActivityEndpointService.uploadActivitySpatial).mockRejectedValue(
      new ApiError({} as never, { status: 401, statusText: 'Unauthorized', url: '/api', body: null } as never, 'Unauthorized')
    );
    renderScreen('?status=PLANNED&base=SU');
    await userEvent.click(await screen.findByText('add-file'));

    await waitFor(() => expect(API.ActivityEndpointService.uploadActivitySpatial).toHaveBeenCalled());
    expect(screen.getByTestId('uploading')).toHaveTextContent('true');
    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled();
  });

  it('shows the loading modal while submitting and an error notification on failure', async () => {
    let rejectCreate!: (reason?: unknown) => void;
    vi.mocked(API.ActivityEndpointService.createActivity).mockImplementation(
      () => new Promise((_, reject) => { rejectCreate = reject; }) as ReturnType<typeof API.ActivityEndpointService.createActivity>
    );
    renderScreen('?status=PLANNED&base=SU');
    await userEvent.click(await screen.findByText('fill-valid'));
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    await userEvent.click(screen.getByRole('button', { name: 'Add activity' }));

    expect(await screen.findByText("This can take a few seconds. Please don't close or refresh this page.")).toBeInTheDocument();

    rejectCreate(new ApiError({} as never, { status: 500, statusText: 'Server Error', url: '/api', body: {} } as never, 'Server Error'));
    expect(await screen.findByText('Creation failure')).toBeInTheDocument();
    expect(screen.getByText('Server error. Please try again or contact support.')).toBeInTheDocument();
  });

  it('returns to activity specifications when switching from non-planting to tree-planting on review with empty units', async () => {
    vi.mocked(API.ActivityEndpointService.getActivityOptions).mockResolvedValue({
      techniqueMethods: [
        { technique: { code: 'CG', description: 'Cone gathering' }, method: null },
        { technique: null, method: null },
      ],
      objectives: [],
      fundingSources: [{ code: 'VG', description: 'Vote general' }],
    });
    renderScreen('?status=PLANNED&base=PL&technique=CG');
    await userEvent.click(await screen.findByText('fill-valid'));
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    await userEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(screen.getByTestId('step')).toHaveTextContent('2');

    await userEvent.click(screen.getByText('edit-definition'));
    await userEvent.click(screen.getByText('Update activity-PL'));

    expect(await screen.findByTestId('step')).toHaveTextContent('1');
    expect(screen.getByTestId('required-error')).toHaveTextContent('true');
  });
});
