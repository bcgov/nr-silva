import { describe, it, expect } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import PlantingActivityDetail from '@/components/OpeningDetails/OpeningActivities/ActivityDetail/PlantingActivityDetail';
import { OpeningActivityDetail } from '@/types/OpeningTypes';

const baseActivity: OpeningActivityDetail = {
  licenseeActivityId: 'LIC-01',
  intraAgencyNumber: '10',
  activityClient: { clientNumber: '00001234', clientName: 'Test Client', locationCode: '00', acronym: 'TC' } as OpeningActivityDetail['activityClient'],
  activityLocation: { locationCode: '00', locationName: 'HQ' } as OpeningActivityDetail['activityLocation'],
  plannedAmount: 8.5,
  treatedAmount: null,
  plannedCost: 100,
  actualCost: null,
  totalPlanting: 300,
  comments: [],
};

describe('PlantingActivityDetail', () => {
  it('groups planting stocks by planting unit using the Figma columns and toolbar', () => {
    const activityDetail: OpeningActivityDetail = {
      ...baseActivity,
      plantingUnits: [
        {
          plantingUnitId: 11,
          unitSeqNo: 1,
          plantedArea: 3.5,
          featureArea: 3.6,
          totalPlanting: 100,
          stocks: [
            {
              species: { code: 'PLI', description: 'lodgepole pine' },
              plantedNumber: 100,
              numberBeyondTransferLimit: 0,
              cbst: false,
              requestId: null,
              lot: '00123',
              bidPricePerTree: null,
            },
          ],
        },
        {
          plantingUnitId: 12,
          unitSeqNo: 2,
          plantedArea: 5.0,
          featureArea: 5.1,
          totalPlanting: 200,
          stocks: [
            {
              species: { code: 'PLI', description: 'lodgepole pine' },
              plantedNumber: 200,
              numberBeyondTransferLimit: 10,
              cbst: false,
              requestId: '2024DCR0001',
              lot: 'V1200',
              bidPricePerTree: null,
            },
          ],
        },
      ],
    };

    render(<PlantingActivityDetail activityDetail={activityDetail} isLoading={false} />);

    expect(screen.getByText('Planting unit 1')).toBeInTheDocument();
    expect(screen.getByText('Planting unit 2')).toBeInTheDocument();
    expect(screen.getByText('Total planting: 100')).toBeInTheDocument();
    expect(screen.getByText('Planted area (ha): 3.5')).toBeInTheDocument();
    expect(screen.getByText('Total planting: 200')).toBeInTheDocument();
    expect(screen.getByText('Planted area (ha): 5')).toBeInTheDocument();
    expect(screen.queryByText(/Total species:/)).not.toBeInTheDocument();

    const unit1Table = screen.getByRole('table', { name: 'Planting unit 1 species table' });
    expect(within(unit1Table).getAllByRole('columnheader').map((h) => h.textContent)).toEqual([
      'Species',
      'Number planted',
      'Number beyond transfer limit',
      'Request ID',
      'Seedlot',
    ]);
    expect(within(unit1Table).getByText('PLI - lodgepole pine')).toBeInTheDocument();
    expect(within(unit1Table).getByText('0')).toBeInTheDocument();
    expect(within(unit1Table).getByText('00123')).toBeInTheDocument();
    const unit2Table = screen.getByRole('table', { name: 'Planting unit 2 species table' });
    expect(within(unit2Table).getByText('V1200')).toBeInTheDocument();
  });

  it('shows empty state inside a planting unit with no stocks', () => {
    const activityDetail: OpeningActivityDetail = {
      ...baseActivity,
      plantingUnits: [
        {
          plantingUnitId: 21,
          unitSeqNo: 1,
          plantedArea: 2.0,
          featureArea: null,
          totalPlanting: 0,
          stocks: [],
        },
      ],
    };

    render(<PlantingActivityDetail activityDetail={activityDetail} isLoading={false} />);

    expect(screen.getByText('Planting unit 1')).toBeInTheDocument();
    expect(screen.getByText('There are no species to show yet')).toBeInTheDocument();
  });

  it('counts distinct species codes on legacy flat planting activities', () => {
    const activityDetail: OpeningActivityDetail = {
      ...baseActivity,
      species: [
        {
          species: { code: 'PLI', description: 'lodgepole pine' },
          plantedNumber: 100,
          numberBeyondTransferLimit: 0,
          cbst: false,
          requestId: null,
          lot: '63155',
          bidPricePerTree: null,
        },
        {
          species: { code: 'PLI', description: 'lodgepole pine' },
          plantedNumber: 150,
          numberBeyondTransferLimit: 5,
          cbst: true,
          requestId: null,
          lot: '63155',
          bidPricePerTree: 0.5,
        },
        {
          species: { code: 'CW', description: 'western redcedar' },
          plantedNumber: 50,
          numberBeyondTransferLimit: 0,
          cbst: false,
          requestId: '2024DCR0001',
          lot: '63156',
          bidPricePerTree: null,
        },
      ],
    };

    render(<PlantingActivityDetail activityDetail={activityDetail} isLoading={false} />);

    expect(screen.getByText('Total species: 2')).toBeInTheDocument();
    expect(screen.getByText('Total planting: 300')).toBeInTheDocument();
    expect(screen.getByRole('table', { name: 'Planting species table' })).toBeInTheDocument();
    expect(screen.getAllByText('No')).toHaveLength(2);
    expect(screen.getByText('Yes')).toBeInTheDocument();
  });
});
