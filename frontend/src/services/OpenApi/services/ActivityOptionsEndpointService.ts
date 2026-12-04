/* generated using openapi-typescript-codegen -- do not edit */
/* istanbul ignore file */
/* tslint:disable */
/* eslint-disable */
import type { ActivityBaseOptionsDto } from '../models/ActivityBaseOptionsDto';
import type { CancelablePromise } from '../core/CancelablePromise';
import { OpenAPI } from '../core/OpenAPI';
import { request as __request } from '../core/request';
export class ActivityOptionsEndpointService {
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
