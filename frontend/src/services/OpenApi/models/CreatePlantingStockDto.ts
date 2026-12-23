/* generated using openapi-typescript-codegen -- do not edit */
/* istanbul ignore file */
/* tslint:disable */
/* eslint-disable */
export type CreatePlantingStockDto = {
    method: CreatePlantingStockDto.method;
    seedlotNumber?: string;
    requestId?: string;
    numberPlanted: number;
    numberBeyondTransferLimit?: number;
};
export namespace CreatePlantingStockDto {
    export enum method {
        SEEDLOT = 'SEEDLOT',
        REQUEST_ID = 'REQUEST_ID',
    }
}

