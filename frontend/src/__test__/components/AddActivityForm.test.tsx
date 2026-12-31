import { describe, it, expect, vi, beforeEach } from 'vitest';
import { useState } from 'react';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import AddActivityForm from '../../components/AddActivityForm';
import ActivityDefinitionCard from '../../components/AddActivityForm/ActivityDefinitionCard';
import {
  ActivityDefinitionType,
  ActivityFormType,
  PlantingStockFormType,
  PlantingUnitFormType,
} from '../../screens/CreateActivity/definitions';
import { ACTIVITY_STEPS, DefaultActivityForm } from '../../screens/CreateActivity/constants';
import API from '../../services/API';
import { ApiError, CreatePlantingStockDto, SparLotDto } from '../../services/OpenApi';

vi.mock('../../services/API', () => ({
  default: {
    CodesEndpointService: {
      getSilvBaseCodes: vi.fn(() => Promise.resolve([{ code: 'SU', description: 'Survey' }])),
    },
    ActivityEndpointService: {
      getActivityOptions: vi.fn(() => Promise.resolve({
        techniqueMethods: [{ technique: null, method: null }],
        objectives: [{ code: 'O1', description: 'Objective one' }],
        fundingSources: [{ code: 'VG', description: 'Vote general' }],
      })),
      uploadUnitSpatial: vi.fn(),
    },
    SparEndpointService: {
      getLot: vi.fn(),
      getRequest: vi.fn(),
    },
  },
}));

vi.mock('../../components/MapPreview', () => ({ default: () => <div data-testid="map-preview" /> }));

type HarnessProps = {
  step: number;
  baseCode?: string;
  techniqueCode?: string;
  status?: ActivityDefinitionType['status'];
  initialForm?: ActivityFormType;
  openingGrossArea?: number;
  showRequiredError?: boolean;
  onFileAdded?: (file: File) => void;
  onEditDefinition?: () => void;
  onEditStep?: (step: number) => void;
};

const Harness = ({ step, baseCode = 'SU', techniqueCode, status = 'PLANNED', initialForm, openingGrossArea, showRequiredError, onFileAdded = vi.fn(), onEditDefinition = vi.fn(), onEditStep = vi.fn() }: HarnessProps) => {
  const [form, setForm] = useState<ActivityFormType>(initialForm ?? structuredClone(DefaultActivityForm));
  return (
    <AddActivityForm
      openingId={123}
      step={step}
      definition={{ status, baseCode, techniqueCode, objectiveCodes: ['O1'] }}
      form={form}
      setForm={setForm}
      openingGrossArea={openingGrossArea}
      showRequiredError={showRequiredError}
      onFileAdded={onFileAdded}
      isUploading={false}
      onEditDefinition={onEditDefinition}
      onEditStep={onEditStep}
    />
  );
};

const renderForm = (props: HarnessProps) => render(
  <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
    <Harness {...props} />
  </QueryClientProvider>
);

describe('AddActivityForm', () => {
  describe('General information step', () => {
    it('shows only planned schedule fields for planned activities, with required labels', async () => {
      renderForm({ step: ACTIVITY_STEPS.generalInformation, showRequiredError: true });
      expect(await screen.findByText('Required information is missing')).toBeInTheDocument();
      expect(screen.queryByLabelText(/Completion date/)).not.toBeInTheDocument();
      expect(screen.queryByLabelText(/Treated area/)).not.toBeInTheDocument();
      expect((await screen.findByText('Funding sources')).closest('label')).toHaveClass('required-label');
      expect(screen.getByText('Planned area (ha)').closest('label')).toHaveClass('required-label');
      expect(screen.getByText('Select a date starting from tomorrow')).toBeInTheDocument();
    });

    it('shows completion fields and makes planned fields optional for completed activities', async () => {
      renderForm({ step: ACTIVITY_STEPS.generalInformation, status: 'COMPLETED' });
      expect(await screen.findByText('Completion date')).toBeInTheDocument();
      expect(screen.getByText('Treated area (ha)').closest('label')).toHaveClass('required-label');
      expect(screen.getByText('Planned area (ha)').closest('label')).not.toHaveClass('required-label');
    });

    it('restricts numeric inputs to digits and the allowed decimals', async () => {
      renderForm({ step: ACTIVITY_STEPS.generalInformation });
      const area = screen.getByRole('textbox', { name: /Planned area/ });
      await userEvent.type(area, 'a1b.25');
      expect(area).toHaveValue('1.2');
      const cost = screen.getByRole('textbox', { name: /Planned cost/ });
      await userEvent.type(cost, '12.5');
      expect(cost).toHaveValue('125');
    });

    it('explains an area above the opening gross area as soon as the input loses focus', async () => {
      renderForm({ step: ACTIVITY_STEPS.generalInformation, openingGrossArea: 79.4 });
      const area = screen.getByRole('textbox', { name: /Planned area/ });
      await userEvent.type(area, '80');
      await userEvent.tab();
      expect(await screen.findByText('Must not exceed the opening gross area of 79.4 ha')).toBeInTheDocument();

      await userEvent.clear(area);
      await userEvent.type(area, '79.4');
      await userEvent.tab();
      expect(screen.queryByText('Must not exceed the opening gross area of 79.4 ha')).not.toBeInTheDocument();
    });
  });

  describe('Activity specifications step', () => {
    it('rejects unsupported files and forwards valid ones', async () => {
      const onFileAdded = vi.fn();
      const { container } = renderForm({ step: ACTIVITY_STEPS.activitySpecifications, onFileAdded });
      expect(await screen.findByText(/Upload the activity map for the survey area/)).toBeInTheDocument();

      const input = container.querySelector('input[type="file"]') as HTMLInputElement;
      fireEvent.change(input, { target: { files: [new File(['x'], 'map.txt', { type: 'text/plain' })] } });
      expect(await screen.findByText('Invalid file')).toBeInTheDocument();
      expect(onFileAdded).not.toHaveBeenCalled();

      const file = new File(['{}'], 'map.geojson', { type: 'application/geo+json' });
      fireEvent.change(container.querySelector('input[type="file"]') as HTMLInputElement, { target: { files: [file] } });
      expect(onFileAdded).toHaveBeenCalledWith(file);
      expect(await screen.findByText('map.geojson')).toBeInTheDocument();
    });

    it('keeps a failed upload marked invalid after its notification is dismissed', async () => {
      const initialForm = structuredClone(DefaultActivityForm);
      initialForm.file = { ...initialForm.file, value: new File(['{}'], 'map.geojson'), isInvalid: true };
      renderForm({ step: ACTIVITY_STEPS.activitySpecifications, initialForm });
      expect(await screen.findByText('Remove or replace the invalid activity map')).toBeInTheDocument();
    });
  });

  describe('Planting specifications', () => {
    const lot = (lotNumber: string) => ({
      lotNumber,
      lotType: SparLotDto.lotType.SEEDLOT,
      speciesCode: 'AC',
      speciesDescription: 'Poplar',
    });

    beforeEach(() => {
      vi.mocked(API.SparEndpointService.getLot).mockReset();
      vi.mocked(API.SparEndpointService.getRequest).mockReset();
      vi.mocked(API.ActivityEndpointService.uploadUnitSpatial).mockReset();
    });

    const renderPlanting = (initialForm?: ActivityFormType, openingGrossArea?: number) =>
      renderForm({ step: ACTIVITY_STEPS.activitySpecifications, baseCode: 'PL', initialForm, openingGrossArea });

    const plantingForm = (stocks: Partial<PlantingStockFormType>[], plantedArea: PlantingUnitFormType['plantedArea'] = {}) => {
      const form = structuredClone(DefaultActivityForm);
      const [unit] = form.plantingUnits!;
      unit!.plantedArea = plantedArea;
      unit!.stocks = stocks.map((stock, index) => ({ ...unit!.stocks[0]!, key: `s${index}`, ...stock }));
      return form;
    };

    const foundSeedlot = (lotNumber: string): Partial<PlantingStockFormType> => ({
      method: { value: CreatePlantingStockDto.method.SEEDLOT },
      seedlotNumber: { value: lotNumber },
      lookup: { input: lotNumber, status: 'found', lot: lot(lotNumber) },
    });

    it('looks the seedlot up in SPAR and clears its species when the seedlot changes', async () => {
      vi.mocked(API.SparEndpointService.getLot).mockResolvedValue(lot('63155'));
      renderPlanting();

      await userEvent.click(await screen.findByText('Seedlot'));
      const seedlot = screen.getByRole('textbox', { name: /Seedlot/ });
      await userEvent.type(seedlot, '63155');
      await userEvent.click(screen.getByRole('button', { name: 'Search seedlot' }));

      expect(await screen.findByDisplayValue('AC - Poplar')).toBeInTheDocument();
      expect(API.SparEndpointService.getLot).toHaveBeenCalledTimes(1);
      expect(API.SparEndpointService.getLot).toHaveBeenCalledWith('63155');

      await userEvent.type(seedlot, '1');
      expect(screen.queryByDisplayValue('AC - Poplar')).not.toBeInTheDocument();
    });

    it('fills the seedlot and species from a request ID, and shows SPAR errors on the input', async () => {
      vi.mocked(API.SparEndpointService.getRequest)
        .mockRejectedValueOnce(new ApiError(
          { method: 'GET', url: '/x' },
          { url: '/x', ok: false, status: 404, statusText: 'Not Found', body: { detail: 'Request 2006DCR0001A not found in SPAR' } },
          'Not Found',
        ))
        .mockResolvedValueOnce({ requestId: '2006DCR0001A', ...lot('63155') });
      renderPlanting();

      await userEvent.click(await screen.findByText('Request ID'));
      await userEvent.type(screen.getByRole('textbox', { name: /Request ID/ }), '2006DCR0001A{enter}');
      expect(await screen.findByText(/Request 2006DCR0001A not found in SPAR/)).toBeInTheDocument();

      await userEvent.click(screen.getByRole('button', { name: 'Retry verification' }));
      expect(await screen.findByDisplayValue('63155')).toBeInTheDocument();
      expect(screen.getByDisplayValue('AC - Poplar')).toBeInTheDocument();
    });

    it('defaults the editable planted area to the map area, and keeps it when the map is removed', async () => {
      vi.mocked(API.ActivityEndpointService.uploadUnitSpatial).mockResolvedValue({ geometryArea: 45.8, geoJson: {}, openingGeoJson: undefined } as Awaited<ReturnType<typeof API.ActivityEndpointService.uploadUnitSpatial>>);
      const { container } = renderPlanting();
      const plantedArea = await screen.findByRole('textbox', { name: /Planted area/ });
      expect(plantedArea).toHaveValue('');
      expect(screen.getByText('Add an activity map to capture more details and compare it with the opening map.')).toBeInTheDocument();
      expect(screen.queryByRole('textbox', { name: /Activity map area/ })).not.toBeInTheDocument();

      const file = new File(['{}'], 'unit.geojson', { type: 'application/geo+json' });
      fireEvent.change(container.querySelector('input[type="file"]') as HTMLInputElement, { target: { files: [file] } });

      await waitFor(() => expect(API.ActivityEndpointService.uploadUnitSpatial).toHaveBeenCalledWith(123, { file }));
      expect(screen.queryByText('Add an activity map to capture more details and compare it with the opening map.')).not.toBeInTheDocument();
      expect(await screen.findByRole('textbox', { name: /Activity map area/ })).toHaveValue('45.8');
      const defaulted = screen.getByRole('textbox', { name: /Planted area/ });
      expect(defaulted).toHaveValue('45.8');

      await userEvent.clear(defaulted);
      await userEvent.type(defaulted, '40');
      await userEvent.tab();
      await userEvent.click(screen.getByRole('button', { name: /unit\.geojson/ }));
      expect(screen.queryByRole('textbox', { name: /Activity map area/ })).not.toBeInTheDocument();
      expect(screen.getByRole('textbox', { name: /Planted area/ })).toHaveValue('40');
    });

    it('adds and removes planting units and stocks with confirmation, renumbering them', async () => {
      renderPlanting();
      expect(await screen.findByText('Planting unit 1')).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: 'Remove planting unit 1' })).not.toBeInTheDocument();

      await userEvent.click(screen.getByRole('button', { name: /Add planting unit/ }));
      expect(screen.getByText('Planting unit 2')).toBeInTheDocument();
      await userEvent.click(screen.getByRole('button', { name: 'Remove planting unit 1' }));
      expect(await screen.findByText('Are you sure you want to remove this planting unit?')).toBeInTheDocument();
      await userEvent.click(screen.getByRole('button', { name: 'Remove planting unit' }));
      expect(screen.queryByText('Planting unit 2')).not.toBeInTheDocument();

      await userEvent.click(screen.getByRole('button', { name: /Add planting stock/ }));
      expect(screen.getByText('Stock 2')).toBeInTheDocument();
      await userEvent.click(screen.getByRole('button', { name: 'Remove stock 1' }));
      expect(await screen.findByText('Are you sure you want to remove this stock?')).toBeInTheDocument();
      await userEvent.click(screen.getByRole('button', { name: 'Remove stock' }));
      expect(screen.queryByText('Stock 2')).not.toBeInTheDocument();
      expect(screen.getByText('Stock 1')).toBeInTheDocument();
    });

    it('sums the number planted of the unit\'s stocks', async () => {
      const initialForm = structuredClone(DefaultActivityForm);
      const [unit] = initialForm.plantingUnits!;
      unit!.stocks = [
        { ...unit!.stocks[0]!, key: 's1', numberPlanted: { value: '20' } },
        { ...unit!.stocks[0]!, key: 's2', numberPlanted: { value: '5' } },
      ];
      renderPlanting(initialForm);
      expect(await screen.findByText('Total planted: 25')).toBeInTheDocument();
    });

    it('shows why a unit map was rejected', async () => {
      vi.mocked(API.ActivityEndpointService.uploadUnitSpatial).mockRejectedValue(new ApiError(
        { method: 'POST', url: '/x' },
        {
          url: '/x', ok: false, status: 400, statusText: 'Bad Request',
          body: { detail: 'Planting unit geometry must be within the opening geometry (up to 12.0 m outside)' },
        },
        'Bad Request',
      ));
      const { container } = renderPlanting();
      await screen.findByText('Planting unit 1');

      const file = new File(['{}'], 'unit.geojson', { type: 'application/geo+json' });
      fireEvent.change(container.querySelector('input[type="file"]') as HTMLInputElement, { target: { files: [file] } });

      expect(await screen.findByText('File upload failed')).toBeInTheDocument();
      expect(screen.getAllByText(/Planting unit geometry must be within the opening geometry/).length).toBeGreaterThan(0);
      expect(screen.queryByRole('textbox', { name: /Activity map area/ })).not.toBeInTheDocument();
    });

    it('explains invalid planting inputs', async () => {
      const form = plantingForm(
        [
          { method: { isInvalid: true } },
          { ...foundSeedlot('63155') },
          { ...foundSeedlot('63155'), seedlotNumber: { value: '63155', isInvalid: true }, numberPlanted: { value: '0', isInvalid: true } },
        ],
        { value: '80', isInvalid: true },
      );
      renderPlanting(form, 79.4);

      expect(await screen.findByText('Select a species identification method')).toBeInTheDocument();
      expect(screen.getByText('This lot is already used by stock 2 of this planting unit')).toBeInTheDocument();
      expect(screen.getByText('Must be greater than 0')).toBeInTheDocument();
      expect(screen.getByText('Must not exceed the opening gross area of 79.4 ha')).toBeInTheDocument();
    });

    it('limits the numbers planted to whole numbers and updates the unit total live', async () => {
      renderPlanting(plantingForm([foundSeedlot('63155')]));
      const planted = await screen.findByRole('textbox', { name: /Number planted/ });
      expect(screen.queryByText(/kg\/ha/)).not.toBeInTheDocument();
      await userEvent.type(planted, '12.5');
      expect(planted).toHaveValue('125');
      expect(screen.getByText('Total planted: 125')).toBeInTheDocument();
    });

    it('collapses a unit and opens it again', async () => {
      renderPlanting();
      expect(await screen.findByText('Stock 1')).toBeInTheDocument();
      await userEvent.click(screen.getByRole('button', { name: 'Collapse planting unit 1' }));
      expect(screen.queryByText('Stock 1')).not.toBeInTheDocument();
      expect(screen.getByText('Total planted: 0')).toBeInTheDocument();
      await userEvent.click(screen.getByRole('button', { name: 'Expand planting unit 1' }));
      expect(screen.getByText('Stock 1')).toBeInTheDocument();
    });

    it('does not look the same seedlot up again once it is found', async () => {
      renderPlanting(plantingForm([foundSeedlot('63155')]));
      await userEvent.click(await screen.findByRole('button', { name: 'Search seedlot' }));
      expect(API.SparEndpointService.getLot).not.toHaveBeenCalled();
    });

    it('shows a request ID stock in the review and leaves out blank units when no trees are planted', async () => {
      const form = plantingForm([{
        method: { value: CreatePlantingStockDto.method.REQUEST_ID },
        requestId: { value: '2006DCR0001A' },
        lookup: { input: '2006DCR0001A', status: 'found', lot: lot('63155') },
        numberPlanted: { value: '0' },
      }], { value: '1.5' });
      form.plantingUnits!.push({ ...structuredClone(DefaultActivityForm).plantingUnits![0]!, key: 'blank-unit' });
      renderForm({ step: ACTIVITY_STEPS.review, baseCode: 'PL', techniqueCode: 'CG', initialForm: form });

      expect(await screen.findByText('2006DCR0001A')).toBeInTheDocument();
      expect(screen.getByText('63155')).toBeInTheDocument();
      expect(screen.queryByText('Planting unit 2')).not.toBeInTheDocument();
    });

    it('lists each unit with its stocks, map and planted area in the review step', async () => {
      const initialForm = structuredClone(DefaultActivityForm);
      const [unit] = initialForm.plantingUnits!;
      unit!.plantedArea = { value: '40' };
      unit!.stocks = [{
        ...unit!.stocks[0]!,
        method: { value: CreatePlantingStockDto.method.SEEDLOT },
        seedlotNumber: { value: '63155' },
        lookup: { input: '63155', status: 'found', lot: lot('63155') },
        numberPlanted: { value: '20' },
      }];
      renderForm({ step: ACTIVITY_STEPS.review, baseCode: 'PL', initialForm });

      expect(await screen.findByText('Planting unit 1')).toBeInTheDocument();
      expect(screen.getByRole('table', { name: 'Planting unit 1 stocks' })).toBeInTheDocument();
      expect(screen.getByRole('columnheader', { name: 'Number planted' })).toBeInTheDocument();
      expect(screen.getByRole('heading', { name: 'Activity map' })).toBeInTheDocument();
      expect(screen.getByText('AC - Poplar')).toBeInTheDocument();
      expect(screen.getByText('40')).toBeInTheDocument();
    });

    it('immediately flags a duplicate lot within the same planting unit as invalid', async () => {
      const initialForm = structuredClone(DefaultActivityForm);
      const unit = initialForm.plantingUnits![0]!;
      unit.stocks = [
        {
          ...unit.stocks[0]!,
          key: 's1',
          method: { value: CreatePlantingStockDto.method.SEEDLOT },
          seedlotNumber: { value: '63155' },
          lookup: { input: '63155', status: 'found', lot: lot('63155') },
        },
        {
          ...unit.stocks[0]!,
          key: 's2',
          method: { value: CreatePlantingStockDto.method.SEEDLOT },
          seedlotNumber: { value: '63155' },
          lookup: { input: '63155', status: 'found', lot: lot('63155') },
        },
      ];

      renderForm({ step: ACTIVITY_STEPS.activitySpecifications, baseCode: 'PL', initialForm });

      expect(await screen.findByText('This lot is already used by stock 1 of this planting unit')).toBeInTheDocument();
      const secondSeedlot = document.getElementById('planting-unit-0-stock-1-seedlotNumber');
      expect(secondSeedlot).toHaveAttribute('data-invalid', 'true');
      expect(screen.getAllByLabelText('Valid')).toHaveLength(1);
    });

    it('sends only one SPAR request when clicking search right after typing in the lot input', async () => {
      let resolveLot!: (value: SparLotDto) => void;
      vi.mocked(API.SparEndpointService.getLot).mockImplementation(
        () => new Promise((resolve) => { resolveLot = resolve; }),
      );
      renderPlanting();

      await userEvent.click(await screen.findByText('Seedlot'));
      const seedlot = screen.getByRole('textbox', { name: /Seedlot/ });
      await userEvent.type(seedlot, '63155');
      await userEvent.click(screen.getByRole('button', { name: 'Search seedlot' }));

      expect(API.SparEndpointService.getLot).toHaveBeenCalledTimes(1);
      resolveLot(lot('63155'));
      expect(await screen.findByDisplayValue('AC - Poplar')).toBeInTheDocument();
    });

    it('preserves planted area edits made while a unit map upload is pending', async () => {
      let resolveUpload!: (value: { geometryArea: number; geoJson: Record<string, unknown>; openingGeoJson: Record<string, unknown> }) => void;
      vi.mocked(API.ActivityEndpointService.uploadUnitSpatial).mockImplementation(
        () => new Promise((resolve) => { resolveUpload = resolve; }) as ReturnType<typeof API.ActivityEndpointService.uploadUnitSpatial>,
      );
      renderPlanting();

      const fileInput = document.getElementById('planting-unit-0-file') as HTMLInputElement;
      const mapFile = new File(['{"type":"FeatureCollection","features":[]}'], 'unit.geojson', { type: 'application/geo+json' });
      fireEvent.change(fileInput, { target: { files: [mapFile] } });

      const plantedArea = screen.getByRole('textbox', { name: /Planted area/ });
      await userEvent.type(plantedArea, '9.5');

      resolveUpload({ geometryArea: 4.2, geoJson: {}, openingGeoJson: {} });

      expect(await screen.findByDisplayValue('4.2')).toBeInTheDocument();
      expect(screen.getByRole('textbox', { name: /Planted area/ })).toHaveValue('9.5');
    });

    it('reopens a collapsed invalid unit when validation produces an updated unit object', async () => {
      const initialForm = plantingForm([], { isInvalid: true });
      const { rerender } = render(
        <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
          <AddActivityForm
            openingId={123}
            step={ACTIVITY_STEPS.activitySpecifications}
            definition={{ status: 'PLANNED', baseCode: 'PL', objectiveCodes: ['O1'] }}
            form={initialForm}
            setForm={vi.fn()}
            onFileAdded={vi.fn()}
            isUploading={false}
            onEditDefinition={vi.fn()}
            onEditStep={vi.fn()}
          />
        </QueryClientProvider>,
      );

      await userEvent.click(screen.getByRole('button', { name: 'Collapse planting unit 1' }));
      expect(screen.queryByRole('textbox', { name: /Planted area/ })).not.toBeInTheDocument();

      const revalidatedForm = {
        ...initialForm,
        plantingUnits: [{ ...initialForm.plantingUnits![0]!, plantedArea: { isInvalid: true } }],
      };
      rerender(
        <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
          <AddActivityForm
            openingId={123}
            step={ACTIVITY_STEPS.activitySpecifications}
            definition={{ status: 'PLANNED', baseCode: 'PL', objectiveCodes: ['O1'] }}
            form={revalidatedForm}
            setForm={vi.fn()}
            onFileAdded={vi.fn()}
            isUploading={false}
            onEditDefinition={vi.fn()}
            onEditStep={vi.fn()}
          />
        </QueryClientProvider>,
      );

      expect(await screen.findByRole('textbox', { name: /Planted area/ })).toBeInTheDocument();
    });

    it('syncs pasted planted area values immediately before blur', async () => {
      const setForm = vi.fn();
      render(
        <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
          <AddActivityForm
            openingId={123}
            step={ACTIVITY_STEPS.activitySpecifications}
            definition={{ status: 'PLANNED', baseCode: 'PL', objectiveCodes: ['O1'] }}
            form={structuredClone(DefaultActivityForm)}
            setForm={setForm}
            onFileAdded={vi.fn()}
            isUploading={false}
            onEditDefinition={vi.fn()}
            onEditStep={vi.fn()}
          />
        </QueryClientProvider>,
      );

      const plantedArea = screen.getByRole('textbox', { name: /Planted area/ });
      fireEvent.paste(plantedArea, { clipboardData: { getData: () => '12.34' } });

      expect(plantedArea).toHaveValue('12.3');
      expect(setForm).toHaveBeenCalled();
      const updater = setForm.mock.calls.at(-1)![0] as (prev: ActivityFormType) => ActivityFormType;
      expect(updater(structuredClone(DefaultActivityForm)).plantingUnits![0]!.plantedArea.value).toBe('12.3');
    });
  });

  describe('Review step', () => {
    it('summarizes the definition and form, and routes edit actions', async () => {
      const onEditDefinition = vi.fn();
      const onEditStep = vi.fn();
      renderForm({
        step: ACTIVITY_STEPS.review,
        initialForm: {
          ...structuredClone(DefaultActivityForm),
          fundingSourceCodes: { id: 'f', value: ['VG'] },
          projectNumber: { id: 'p', value: 'PRJ-1' },
        },
        onEditDefinition,
        onEditStep,
      });

      expect(await screen.findByText('SU - Survey')).toBeInTheDocument();
      expect(await screen.findByText('O1 - Objective one')).toBeInTheDocument();
      expect(screen.getByText('VG - Vote general')).toBeInTheDocument();
      expect(screen.getByText('PRJ-1')).toBeInTheDocument();

      await userEvent.click(screen.getByRole('button', { name: /Edit activity details/ }));
      expect(onEditDefinition).toHaveBeenCalled();
      await userEvent.click(screen.getByRole('button', { name: /Edit general information/ }));
      expect(onEditStep).toHaveBeenCalledWith(ACTIVITY_STEPS.generalInformation);
      await userEvent.click(screen.getByRole('button', { name: /Edit activity specifications/ }));
      expect(onEditStep).toHaveBeenCalledWith(ACTIVITY_STEPS.activitySpecifications);
    });
  });

  describe('Activity definition card', () => {
    const renderCard = (objectiveCodes: string[]) => render(
      <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
        <ActivityDefinitionCard definition={{ status: 'PLANNED', baseCode: 'SU', objectiveCodes }} />
      </QueryClientProvider>
    );

    it('shows a single objective as code and description', async () => {
      renderCard(['O1']);
      expect(await screen.findByText('O1 - Objective one')).toBeInTheDocument();
    });

    it('shows several objectives as codes, with descriptions in tooltips', async () => {
      renderCard(['O1', 'O2']);
      expect(await screen.findByRole('button', { name: 'O1' })).toBeInTheDocument();
      expect(screen.getByRole('button', { name: 'O2' })).toBeInTheDocument();
      expect(screen.queryByText('O1 - Objective one')).not.toBeInTheDocument();
    });
  });
});
