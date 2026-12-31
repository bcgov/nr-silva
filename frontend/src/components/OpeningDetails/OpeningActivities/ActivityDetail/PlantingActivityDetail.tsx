import { Column, Grid, SkeletonText, Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@carbon/react";

import { ActivityDetailProps } from "./definitions";

import TableSkeleton from "../../../TableSkeleton";
import EmptySection from "../../../EmptySection";

import { PLACE_HOLDER, UNIQUE_CHARACTERS_UNICODE } from "@/constants";
import { codeDescriptionToDisplayText } from "@/utils/multiSelectUtils";
import { CodeDescriptionDto } from "@/services/OpenApi";
import { OpeningActivitySpeciesDetailsDto } from "@/types/OpeningTypes";
import { PlantingHeaders, PlantingUnitHeaders } from "./constants";

const getDistinctSpeciesCount = (rows?: OpeningActivitySpeciesDetailsDto[]): number | string => {
  if (!rows) return PLACE_HOLDER;
  return new Set(rows.map((row) => row.species?.code).filter(Boolean)).size;
};

const PlantingActivityDetail = ({ activityDetail, isLoading }: ActivityDetailProps) => {
  const plantingUnits = activityDetail?.plantingUnits ?? [];

  const renderCellContent = (
    data: CodeDescriptionDto | string | number | boolean | null,
    columnKey: string,
  ) => {
    if (data === null || data === undefined || data === "") { return PLACE_HOLDER; }

    if (columnKey === "species") {
      return codeDescriptionToDisplayText(data as CodeDescriptionDto);
    } else if (columnKey === "cbst") {
      return data as boolean ? "Yes" : "No";
    }

    return String(data);
  };

  return (
    <Grid className="activity-detail-content-grid">
      <Column sm={4} md={4} lg={16}>
        {isLoading ? (
          <SkeletonText className="activity-detail-content-title" />
        ) : (
          <h6 className="activity-detail-content-title">
            Planting specifications
          </h6>
        )}
      </Column>

      {!isLoading && plantingUnits.length > 0 ? (
        <Column sm={16} md={16} lg={16}>
          <div className="planting-unit-detail-list">
            {plantingUnits.map((unit) => (
              <div className="planting-unit-detail-section" key={unit.plantingUnitId}>
                <h6 className="planting-unit-detail-title">{`Planting unit ${unit.unitSeqNo}`}</h6>
                <div className="species-table-container">
                  <div className="species-table-title-section">
                    <p className="species-table-title-section-body">{`Total planting: ${unit.totalPlanting ?? PLACE_HOLDER}`}</p>
                    <p className="species-table-title-section-body">{`${UNIQUE_CHARACTERS_UNICODE.PIPE}`}</p>
                    <p className="species-table-title-section-body">{`Planted area (ha): ${unit.plantedArea ?? PLACE_HOLDER}`}</p>
                  </div>
                  {unit.stocks.length > 0 ? (
                    <Table
                      className="default-zebra-table species-table"
                      aria-label={`Planting unit ${unit.unitSeqNo} species table`}
                      useZebraStyles
                    >
                      <TableHead>
                        <TableRow>
                          {PlantingUnitHeaders.map((header) => (
                            <TableHeader key={header.key}>{header.header}</TableHeader>
                          ))}
                        </TableRow>
                      </TableHead>
                      <TableBody>
                        {unit.stocks.map((row, rowIndex) => (
                          <TableRow key={`${unit.plantingUnitId}-${row.species?.code ?? 'unknown'}-${row.requestId ?? ''}-${row.lot ?? ''}-${rowIndex}`}>
                            {PlantingUnitHeaders.map((header) => (
                              <TableCell className="species-table-cell" key={header.key}>
                                {renderCellContent(row[header.key], header.key)}
                              </TableCell>
                            ))}
                          </TableRow>
                        ))}
                      </TableBody>
                    </Table>
                  ) : (
                    <EmptySection
                      pictogram="Magnify"
                      title="There are no species to show yet"
                      description=""
                    />
                  )}
                </div>
              </div>
            ))}
          </div>
        </Column>
      ) : (
        <Column sm={16} md={16} lg={16}>
          <div className="species-table-container">
            <div className="species-table-title-section">
              <p className="species-table-title-section-body">{`Total planting: ${activityDetail?.totalPlanting ?? PLACE_HOLDER}`}</p>
              <p className="species-table-title-section-body">{`${UNIQUE_CHARACTERS_UNICODE.PIPE}`}</p>
              <p className="species-table-title-section-body">{`Total species: ${getDistinctSpeciesCount(activityDetail?.species)}`}</p>
            </div>
            {/* Table Skeleton */}
            {
              isLoading ? (
                <TableSkeleton
                  headers={PlantingHeaders}
                  showToolbar={false}
                  showHeader={false} />
              ) : null
            }
            {/* Empty Table */}
            {
              !isLoading && !activityDetail?.species?.length ? (
                <EmptySection
                  pictogram="Magnify"
                  title="There are no species to show yet"
                  description=""
                />
              ) : null
            }
            {/* Loaded table content */}
            {
              !isLoading && activityDetail?.species?.length ?
                (
                  <Table
                    className="default-zebra-table species-table"
                    aria-label="Planting species table"
                    useZebraStyles>
                    <TableHead>
                      <TableRow>
                        {
                          PlantingHeaders.map((header) => (
                            <TableHeader key={header.key}>{header.header}</TableHeader>
                          ))
                        }
                      </TableRow>
                    </TableHead>
                    <TableBody>
                      {
                        activityDetail?.species.map((row, rowIndex) => {
                          return (
                            <TableRow key={`${row.species?.code ?? 'unknown'}-${row.requestId ?? ''}-${row.lot ?? ''}-${rowIndex}`}>
                              {
                                PlantingHeaders.map((header) => {
                                  return (
                                    <TableCell className="species-table-cell" key={header.key}>
                                      {renderCellContent(row[header.key], header.key)}
                                    </TableCell>
                                  )
                                })
                              }
                            </TableRow>
                          )
                        })
                      }
                    </TableBody>
                  </Table>
                )
                : null
            }
          </div>
        </Column>
      )}
    </Grid>
  );
};

export default PlantingActivityDetail;
