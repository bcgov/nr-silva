import React from "react";
import { Column, Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@carbon/react";
import { MapBoundaryVegetation } from "@carbon/icons-react";
import DisplayField from "@/components/DisplayField";
import { PLACE_HOLDER } from "@/constants";
import { CreatePlantingStockDto } from "@/services/OpenApi";
import { PlantingStockFormType, PlantingUnitFormType } from "@/screens/CreateActivity/definitions";
import { isBlankPlantingStock, isBlankPlantingUnit } from "@/screens/CreateActivity/utils";

const STOCK_HEADERS = [
  'Stock',
  'Method',
  'Request ID',
  'Seedlot',
  'Species',
  'Number planted',
  'Beyond transfer limit',
];

const stockCells = (stock: PlantingStockFormType, stockIndex: number) => {
  const isSeedlot = stock.method.value === CreatePlantingStockDto.method.SEEDLOT;
  const lot = stock.lookup?.status === 'found' ? stock.lookup.lot : undefined;
  return [
    `Stock ${stockIndex + 1}`,
    isSeedlot ? 'Seedlot' : 'Request ID',
    isSeedlot ? PLACE_HOLDER : stock.requestId.value ?? PLACE_HOLDER,
    lot?.lotNumber ?? stock.seedlotNumber.value ?? PLACE_HOLDER,
    lot ? `${lot.speciesCode} - ${lot.speciesDescription}` : PLACE_HOLDER,
    stock.numberPlanted.value ?? PLACE_HOLDER,
    stock.numberBeyondTransferLimit.value ?? PLACE_HOLDER,
  ];
};

type PlantingReviewProps = {
  units: PlantingUnitFormType[];
  plants: boolean;
};

/** Planting units, stocks and maps shown in the Review step; blank units and stocks are not sent when no trees are planted. */
const PlantingReview = ({ units, plants }: PlantingReviewProps) => (
  <>
    {units
      .filter((unit) => plants || !isBlankPlantingUnit(unit))
      .map((unit, unitIndex) => {
        const stocks = unit.stocks.filter((stock) => plants || !isBlankPlantingStock(stock));
        return (
          <React.Fragment key={unit.key}>
            {unitIndex > 0 ? (
              <Column sm={4} md={8} lg={16}>
                <hr className="default-hr" />
              </Column>
            ) : null}
            <Column sm={4} md={8} lg={16} className="planting-review-unit">
              <h4 className="activity-review-subtitle">
                <MapBoundaryVegetation />
                {`Planting unit ${unitIndex + 1}`}
              </h4>
              {stocks.length ? (
                <Table size="sm" useZebraStyles={false} aria-label={`Planting unit ${unitIndex + 1} stocks`}>
                  <TableHead>
                    <TableRow>
                      {STOCK_HEADERS.map((header) => <TableHeader key={header}>{header}</TableHeader>)}
                    </TableRow>
                  </TableHead>
                  <TableBody>
                    {stocks.map((stock, stockIndex) => (
                      <TableRow key={stock.key}>
                        {stockCells(stock, stockIndex).map((cell, cellIndex) => (
                          <TableCell key={STOCK_HEADERS[cellIndex]}>{cell}</TableCell>
                        ))}
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              ) : null}
              <hr className="default-hr" />
              <div className="planting-review-map">
                <h4 className="activity-review-subtitle">
                  <MapBoundaryVegetation />
                  Activity map
                </h4>
                <DisplayField label="File" value={unit.file.value?.name} />
                <DisplayField label="Activity map area (ha)" value={unit.file.validatedObj?.geometryArea} />
                <DisplayField label="Planted area (ha)" value={unit.plantedArea.value} />
              </div>
            </Column>
          </React.Fragment>
        );
      })}
  </>
);

export default PlantingReview;
