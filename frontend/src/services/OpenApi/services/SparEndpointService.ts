/* generated using openapi-typescript-codegen -- do not edit */
/* istanbul ignore file */
/* tslint:disable */
/* eslint-disable */
import type { SparLotDto } from '../models/SparLotDto';
import type { SparRequestDto } from '../models/SparRequestDto';
import type { CancelablePromise } from '../core/CancelablePromise';
import { OpenAPI } from '../core/OpenAPI';
import { request as __request } from '../core/request';
export class SparEndpointService {
    /**
     * Find a sowing request
     * The request ID is the sowing year, the org unit code, the request number and an optional item, which defaults to A (e.g. 2006DCR0001A). Returns the lot of the request and the species it gives.
     * @param requestId SPAR request ID
     * @returns SparRequestDto Request found
     * @throws ApiError
     */
    public static getRequest(
        requestId: string,
    ): CancelablePromise<SparRequestDto> {
        return __request(OpenAPI, {
            method: 'GET',
            url: '/api/spar/requests/{requestId}',
            path: {
                'requestId': requestId,
            },
            errors: {
                400: `Invalid request ID, or the request has no lot with a valid tree species`,
                404: `Request not found in SPAR`,
                503: `SPAR is unavailable`,
            },
        });
    }
    /**
     * Find a seedlot or veg lot
     * A numeric lot number is a seedlot, padded with leading zeros to 5 digits; a lot number starting with V is a veg lot, padded with trailing zeros to 5 characters. Returns the lot and the species it gives.
     * @param lotNumber Seedlot number or veg lot ID
     * @returns SparLotDto Lot found
     * @throws ApiError
     */
    public static getLot(
        lotNumber: string,
    ): CancelablePromise<SparLotDto> {
        return __request(OpenAPI, {
            method: 'GET',
            url: '/api/spar/lots/{lotNumber}',
            path: {
                'lotNumber': lotNumber,
            },
            errors: {
                400: `Invalid lot number, or the lot has no valid tree species`,
                404: `Lot not found in SPAR`,
                503: `SPAR is unavailable`,
            },
        });
    }
}
