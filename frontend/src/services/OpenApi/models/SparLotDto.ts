/* generated using openapi-typescript-codegen -- do not edit */
/* istanbul ignore file */
/* tslint:disable */
/* eslint-disable */
export type SparLotDto = {
    lotNumber: string;
    lotType: SparLotDto.lotType;
    speciesCode: string;
    speciesDescription: string;
};
export namespace SparLotDto {
    export enum lotType {
        SEEDLOT = 'SEEDLOT',
        VEG_LOT = 'VEG_LOT',
    }
}

