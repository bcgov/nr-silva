/* generated using openapi-typescript-codegen -- do not edit */
/* istanbul ignore file */
/* tslint:disable */
/* eslint-disable */
export type SparRequestDto = {
    requestId: string;
    lotNumber: string;
    lotType: SparRequestDto.lotType;
    speciesCode: string;
    speciesDescription: string;
};
export namespace SparRequestDto {
    export enum lotType {
        SEEDLOT = 'SEEDLOT',
        VEG_LOT = 'VEG_LOT',
    }
}

