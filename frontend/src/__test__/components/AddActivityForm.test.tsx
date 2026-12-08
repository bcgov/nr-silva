import { describe, it, expect, vi } from 'vitest';
import { useState } from 'react';
import { render, screen, fireEvent } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import AddActivityForm from '../../components/AddActivityForm';
import ActivityDefinitionCard from '../../components/AddActivityForm/ActivityDefinitionCard';
import { ActivityDefinitionType, ActivityFormType } from '../../screens/CreateActivity/definitions';
import { ACTIVITY_STEPS, DefaultActivityForm } from '../../screens/CreateActivity/constants';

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
    },
  },
}));

vi.mock('../../components/MapPreview', () => ({ default: () => <div data-testid="map-preview" /> }));

type HarnessProps = {
  step: number;
  status?: ActivityDefinitionType['status'];
  initialForm?: ActivityFormType;
  openingGrossArea?: number;
  showRequiredError?: boolean;
  onFileAdded?: (file: File) => void;
  onEditDefinition?: () => void;
  onEditStep?: (step: number) => void;
};

const Harness = ({ step, status = 'PLANNED', initialForm, openingGrossArea, showRequiredError, onFileAdded = vi.fn(), onEditDefinition = vi.fn(), onEditStep = vi.fn() }: HarnessProps) => {
  const [form, setForm] = useState<ActivityFormType>(initialForm ?? structuredClone(DefaultActivityForm));
  return (
    <AddActivityForm
      step={step}
      definition={{ status, baseCode: 'SU', objectiveCodes: ['O1'] }}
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
