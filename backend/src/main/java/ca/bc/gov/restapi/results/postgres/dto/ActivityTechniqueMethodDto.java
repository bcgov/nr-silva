package ca.bc.gov.restapi.results.postgres.dto;

import ca.bc.gov.restapi.results.common.dto.CodeDescriptionDto;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * A technique and method combination that can be used with an activity base.
 *
 * @param technique the technique, or null when the base is used without a technique
 * @param method the method, or null when the base and technique are used without a method
 */
public record ActivityTechniqueMethodDto(
    @Schema(types = {"object", "null"}, requiredMode = Schema.RequiredMode.REQUIRED)
        CodeDescriptionDto technique,
    @Schema(types = {"object", "null"}, requiredMode = Schema.RequiredMode.REQUIRED)
        CodeDescriptionDto method) {}
