/* generated using openapi-typescript-codegen -- do not edit */
/* istanbul ignore file */
/* tslint:disable */
/* eslint-disable */
import type { ActivityBaseOptionsDto } from '../models/ActivityBaseOptionsDto';
import type { ActivitySpatialUploadResponseDto } from '../models/ActivitySpatialUploadResponseDto';
import type { CreateActivityRequestDto } from '../models/CreateActivityRequestDto';
import type { CreateActivityResponseDto } from '../models/CreateActivityResponseDto';
import type { CancelablePromise } from '../core/CancelablePromise';
import { OpenAPI } from '../core/OpenAPI';
import { request as __request } from '../core/request';
export class ActivityEndpointService {
    /**
     * Create an activity
     * Creates a planned or completed activity under an opening, with a basic base code or the Planting base (PL) and its planting units. Checks run in this order: the opening exists (404), the user has access to it (403), the optional spatial files are read and scanned for viruses (400/422), and then the request and the files are validated (400), including the lots of planting stock in SPAR (503 when SPAR is unavailable). Nothing is saved when the request or a file is invalid.
     * @param openingId Opening the activity is created under
     * @param formData
     * @returns CreateActivityResponseDto Activity created
     * @throws ApiError
     */
    public static createActivity(
        openingId: number,
        formData?: {
            data: CreateActivityRequestDto;
            /**
             * Optional spatial file (GeoJSON or GML), up to 25MB; an empty file is ignored. Not allowed for a Planting activity
             */
            file?: Blob;
            /**
             * Optional maps of the planting units of a Planting activity (GeoJSON or GML), up to 25MB each; a planting unit references its map by position with fileIndex, starting at 0
             */
            unitFiles?: Array<Blob>;
        },
    ): CancelablePromise<CreateActivityResponseDto> {
        return __request(OpenAPI, {
            method: 'POST',
            url: '/api/openings/{openingId}/activities',
            path: {
                'openingId': openingId,
            },
            formData: formData,
            mediaType: 'multipart/form-data',
            errors: {
                400: `Invalid request or spatial file, an activity or planting unit geometry is not within the opening geometry, planting unit maps overlap, or a lot of planting stock is not found in SPAR; every violation is listed as 'field: message'`,
                403: `The user has no allowed role for the primary licensee client of the opening`,
                404: `Opening not found`,
                422: `Upload rejected by the virus scanner`,
                503: `SPAR is unavailable to validate the lots of planting stock`,
            },
        });
    }
    /**
     * Upload a planting unit spatial file
     * Validates and processes the map of one planting unit of a Planting activity, with the same rules as the activity spatial file: one Polygon or MultiPolygon feature from a GeoJSON or GML file, within the opening geometry (touching its boundary is allowed; the check is skipped when the opening has no geometry). Returns the geometry in EPSG:4326 and its area in hectares, with the geometry of the opening, without persisting data. Overlaps with the other planting units are checked when the activity is created.
     * @param openingId Opening the activity is created under
     * @param formData
     * @returns ActivitySpatialUploadResponseDto Processed spatial geometry and opening data
     * @throws ApiError
     */
    public static uploadUnitSpatial(
        openingId: number,
        formData?: {
            /**
             * Spatial file (GeoJSON or GML), up to 25MB
             */
            file: Blob;
        },
    ): CancelablePromise<ActivitySpatialUploadResponseDto> {
        return __request(OpenAPI, {
            method: 'POST',
            url: '/api/openings/{openingId}/activities/units/spatial/upload',
            path: {
                'openingId': openingId,
            },
            formData: formData,
            mediaType: 'multipart/form-data',
            errors: {
                400: `Invalid spatial file, or geometry not within the opening geometry`,
                404: `Opening not found`,
                422: `Upload rejected by the virus scanner`,
            },
        });
    }
    /**
     * Upload an activity spatial file
     * Validates and processes one Polygon or MultiPolygon feature from a GeoJSON or GML file. Returns the geometry in EPSG:4326 and its area in hectares, with the gross area and the geometry of the opening, without persisting data. The geometry must be within the opening geometry (touching its boundary is allowed); the check is skipped when the opening has no geometry.
     * @param openingId Opening the activity is created under
     * @param formData
     * @returns ActivitySpatialUploadResponseDto Processed spatial geometry and opening data
     * @throws ApiError
     */
    public static uploadActivitySpatial(
        openingId: number,
        formData?: {
            /**
             * Spatial file (GeoJSON or GML), up to 25MB
             */
            file: Blob;
        },
    ): CancelablePromise<ActivitySpatialUploadResponseDto> {
        return __request(OpenAPI, {
            method: 'POST',
            url: '/api/openings/{openingId}/activities/spatial/upload',
            path: {
                'openingId': openingId,
            },
            formData: formData,
            mediaType: 'multipart/form-data',
            errors: {
                400: `Invalid spatial file, or geometry not within the opening geometry`,
                404: `Opening not found`,
                422: `Upload rejected by the virus scanner`,
            },
        });
    }
    /**
     * Get activity options for a base
     * Lists the technique and method combinations, objectives and funding sources that can be used with the base. Only codes currently in effect are returned. An unknown base returns empty lists.
     * @param baseCode Activity base code
     * @returns ActivityBaseOptionsDto OK
     * @throws ApiError
     */
    public static getActivityOptions(
        baseCode: string,
    ): CancelablePromise<ActivityBaseOptionsDto> {
        return __request(OpenAPI, {
            method: 'GET',
            url: '/api/codes/silv-base/{baseCode}/activity-options',
            path: {
                'baseCode': baseCode,
            },
        });
    }
}
