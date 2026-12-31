# Create an Activity - Draft

## 1. Purpose

Users can create activities under an Opening in Silva. Activities are created and submitted one at a time.

This document describes:

- The common activity creation flow
- Planned and Completed activity requirements
- Basic activity bases
- Non-basic activity bases (Planting)
- Form validation and submission behaviour
- Planting-specific requirements
- API contract for the create activity endpoint

---

## 2. Activity Types

### 2.1 Activity Setup

Selecting "Add activity" on the Opening Activities tab opens the Add activity modal. The user defines the activity there before entering the step-by-step form:

| Field | Requirement | Input | Business rules |
|---|---|---|---|
| Activity status | Required | Selectable tiles | Planned (default) or Completed |
| Base | Required | Dropdown | Basic bases only (see 2.3) |
| Technique | Conditional | Combo box | Filtered by base; required when no valid combination without one exists (see 4.3) |
| Method | Conditional | Combo box | Filtered by base and technique (see 4.3) |
| Objectives | Optional | Multi-select | Up to five, filtered by base (see 4.3) |

Changing the base clears technique, method and objectives. Selecting "Start activity" opens the form with the definition stored in the URL query (`status`, `base`, `technique`, `method`, repeated `objectives`). If the query is missing or invalid, the form page shows the Add activity modal again.

### 2.2 Step-by-step Form

The definition is shown in an "Activity definition" card above a three-step progress indicator:

1. General information: funding, schedule and area, licensee details
2. Activity specifications: optional activity map upload
3. Review: summary of all entries with "Edit" buttons per section, plus an optional comment

The user cannot move to the next step while the current step has missing or invalid fields. Silva highlights the invalid fields and shows a "Required information is missing" notification. "Back" returns to the previous step without validation.

### 2.3 Basic and Non-basic Activity Bases

Basic activity bases do not require an additional base-specific information section.

Basic activity bases: AU, BR, CC, CM, EP, FE, HC, HI, JS, LB, PC, PR, RC, RD, SP, ST, SU, SX.

The following are non-basic activity bases:

- Planting
- Direct seeding
- Native species planting — a new activity base code introduced in Silva

Survey (SU) and Site preparation (SP) are basic activities and record no extra data.

Non-basic activity bases (Planting `PL`, Direct seeding `DS`) require an additional information section and are not yet offered in the Add activity modal. Disturbance (`DN`) is never offered.

This draft includes the additional requirements for Planting. Requirements for the other non-basic activity bases will be added later.

The create activity endpoint accepts the basic bases and Planting (`PL`). Any other base code is rejected.

---

## 3. Changing the Activity Definition

On the Review step, "Edit activity details" reopens the Add activity modal prefilled with the current definition.

- Changing only technique, method or objectives keeps the information entered in the steps.
- Changing the status or base when the steps contain information displays a confirmation modal warning that the entered information will be cleared. On confirmation, the form is reset and returns to step 1.

---

## 4. Planned Activity

When the user selects Planned, the following sections appear after an activity base has been selected:

- Activity Information
- Spatial Information, when applicable
- A base-specific section when a non-basic activity base is selected

### 4.1 Planned Activity Information

| Field | Requirement | Input | Business rules |
|---|---|---|---|
| Technique | Optional | Single-select | The user can select up to one technique. Only options currently in effect can be selected, and only techniques that can be used with the selected activity base (see 4.3). |
| Method | Optional | Single-select | The user can select up to one method. Only options currently in effect can be selected, and only methods that can be used with the selected activity base and technique (see 4.3). |
| Objectives | Optional | Multi-select | The user can select up to five objectives. Only options currently in effect can be selected, and only objectives that can be used with the selected activity base (see 4.3). |
| Funding sources | Required | Multi-select | The user can select up to five funding sources. Only options currently in effect can be selected, and only funding sources that can be used with the selected activity base (see 4.3). |
| Project number | Optional | Text | This replaces the term “Intra-agency Number” used in RESULTS. |
| Planned date | Required | Date | The date must be later than the current date. |
| Planned area | Required | Number, in hectares | The area cannot exceed the gross area of the Opening under which the activity is being created. |
| Planned cost | Optional | Number, in dollars | Records the expected cost of the activity. |
| Licensee activity ID | Optional | Text | Allows users to record an identifier used as a reference in their own systems. |
| Comment | Optional | Text | Allows the user to provide additional information about the activity. |

### 4.2 Funding Sources

Silva allows users to select multiple funding sources for one activity.

This differs from RESULTS, where users can select only one funding source.

### 4.3 Options Depending on the Activity Base

The same rules apply to Planned and Completed activities, as in RESULTS (Results 317, `RESULTS_ATU.validate`).

- Technique and Method: the activity base, technique and method must be a combination defined in `silva.silv_activity_xref`. Choosing a base filters the techniques, and choosing a technique filters the methods. An empty technique or method is only valid when the table defines the combination without one.
- Objectives: each objective must be defined for the base in `silva.silv_base_objective_xref`.
- Funding sources: each funding source must be defined for the base in `silva.silv_base_funding_xref`.

The three tables mirror the RESULTS tables `SILV_ACTIVITY_XREF`, `SILV_BASE_OBJECTIVE_XREF` and `SILV_BASE_FUNDING_XREF`. The migrations `V4.0.13` and `V4.0.14` create them and their foreign keys to the code tables. Their data is loaded separately, like the other reference tables; the integration tests load it from `V999.0.4__test_data_activity_xref.sql`.

---

## 5. Completed Activity

When the user selects Completed, the user must select an activity base in the same way as for a Planned activity.

The Activity Information section contains the same fields as the Planned activity form, plus the following fields.

### 5.1 Additional Completed Activity Information

| Field | Requirement | Input | Business rules |
|---|---|---|---|
| Completion date | Required | Date | The date can be any point in time. No past or future date restriction has been specified. |
| Treated area | Required | Number, in hectares | The treated area cannot exceed the Opening’s gross area. |
| Actual cost | Optional | Number, in dollars | Records the actual cost of completing the activity. |

### 5.2 Treated Area Validation

If the treated area exceeds the Opening’s gross area:

- The field is invalid.
- An input-level error message is displayed.
- The error message includes the actual gross area of the Opening.

The same applies to the planned area. Both checks are also enforced by the backend. The gross area is the Opening’s own value, falling back to its prime cut block’s value; when neither is recorded, the areas are not checked against it.

---

## 6. Spatial Information

The Spatial Information section has the same behaviour for Planned and Completed activities.

### 6.1 Availability

The activity-level spatial file upload is optional.

The upload field is not displayed when the activity base is:

- Planting
- Native Plants

### 6.2 Supported Files

Users can select a file or drag and drop it into the upload field.

| Requirement | Rule |
|---|---|
| Supported formats | GeoJSON and GML |
| Maximum file size | 25 MB |
| Upload requirement | Optional |

### 6.3 Spatial File Validation

Validation begins automatically after the user selects a file.

The validation returns either:

- A successful result; or
- An error result
- Outside of the opening boundary

If validation is successful, Silva displays a map preview of the activity area.

A file that fails validation causes the spatial input to remain invalid until the user provides a valid file or removes the optional file.

---

## 7. Basic Activity Form Actions

For a basic activity base, the three steps make up the complete form.

The actions at the bottom of the form are:

- Cancel (step 1) or Back (steps 2 and 3)
- Next (steps 1 and 2) or Add activity (step 3)

### 7.1 Cancel

If the form is empty, selecting Cancel returns the user to the Activity tab on the Opening details page.

If the form has been touched, selecting Cancel displays a confirmation modal before the user leaves the form.

### 7.2 Create Activity

When the user selects Add activity on the Review step, Silva validates the step before submitting the activity.

#### Validation Fails

The form is not submitted if one or more inputs:

- Contain an error
- Are required but empty
- Have failed validation

Silva displays the relevant error state or message for each invalid input.

The user remains on the form and can correct the errors.

#### Validation Succeeds

If the form is valid, Silva submits the activity for server-side processing.

##### Submission Fails

If submission fails:

- The user remains on the activity creation page.
- Silva displays an error notification.
- The information entered in the form is retained.
- The user can try submitting the form again.

##### Submission Succeeds

If submission succeeds:

1. The user is returned to the Opening details page.
2. The page automatically scrolls to the Silviculture Activities section.
3. The Silviculture Activities accordion is expanded.
4. The newly created activity row is highlighted in the activities table.

---

## 8. Non-basic Activity Bases

A non-basic activity includes:

- The common Activity Information section
- The applicable Spatial Information section
- An additional section containing information specific to the selected activity base

The following sections document the Planting activity base, which the create activity endpoint supports in PostgreSQL mode.

---

## 9. Planting Activity

When the selected activity base is Planting, Silva displays a Planting Specifications section below the Activity Information section.

The Planting Specifications section contains one or more Planting Units. Planting Units are new in Silva: RESULTS recorded planting stock directly on the activity.

The same structure and rules apply to Planned and Completed Planting activities.

### 9.1 Planting Unit

Each Planting Unit contains the following information.

| Field | Requirement | Input | Business rules |
|---|---|---|---|
| Planted area | Required | Number, in hectares | Greater than 0, with one decimal. Cannot exceed the Opening's gross area. When a map is uploaded, its area is shown read-only next to the planted area and becomes the default planted area, which the user can still change (as in Create Opening). |
| Total planted | Display only | Calculated value | Displays the sum of Number planted across all Planting Stocks in the Planting Unit. |
| Planting Stocks | Required | Repeatable section | Each Planting Unit must contain at least one Planting Stock, unless the activity plants no trees (9.4). |
| Activity map | Optional | Spatial file upload | Records the polygon of the Planting Unit (see 11). |

Planting Units have no name. They are numbered by their position (Planting unit 1, 2, 3, ...); removing a unit renumbers the units after it.

The sum of the Planting Units' planted areas is not checked against the activity's planned or treated area.

### 9.2 Planting Unit Spatial Rules

- The map of each Planting Unit must be within the Opening geometry, with the same rule and tolerance as the activity map (6.3). This is checked when the map is uploaded (11.1) and again when the activity is saved.
- The maps of different Planting Units in the same activity cannot overlap. Touching is allowed. Shared boundaries can cross by a few metres after rounding and vertex thinning, so maps only overlap when one reaches more than 4 m into the other (`PLANTING_UNIT_OVERLAP_TOLERANCE_METERS`).

### 9.3 Adding and Removing Planting Units

When the Planting form is initialized:

- One Planting Unit is displayed.
- An activity must always contain at least one Planting Unit.
- The initial Planting Unit cannot be removed while it is the only unit.

The user can select Add planting unit to add another Planting Unit.

When the activity contains more than one Planting Unit:

- A Remove planting unit button appears on every Planting Unit.
- The user can remove a Planting Unit.
- The last remaining Planting Unit cannot be removed.

### 9.4 Planting Activities That Plant No Trees

As in RESULTS (`RESULTS_ACTIVITY_VALIDATION.IS_PLANT_STOCK_MANDATORY`), a Planting activity with the technique `CG` or `SE`, or the method `LAYOT`, `BAGS` or `VEXAR`, does not plant trees. For these activities:

- Planting Units are optional, and a Planting Unit may have no Planting Stock.
- Number planted may be 0.

---

## 10. Planting Stock

Each Planting Unit must contain one or more Planting Stocks, unless the activity plants no trees (9.4).

### 10.1 Planting Stock Information

| Field | Requirement | Input | Business rules |
|---|---|---|---|
| Identification method | Required | Seedlot or Request ID | How the lot of the stock is identified. |
| Seedlot number | Required when the method is Seedlot | Text | A seedlot number or a veg lot ID. The lot must exist in SPAR. |
| Request ID | Required when the method is Request ID | Text | A SPAR sowing request. The request gives the seedlot or veg lot. |
| Seedlot | Display only | Derived value | When the method is Request ID, the lot of the request. |
| Species | Display only | Derived value | The species of the lot in SPAR. |
| Number planted | Required | Whole number | Greater than 0, or 0 or more when the activity plants no trees (9.4). Included in the Total planted calculation for the Planting Unit. |
| Number beyond transfer limit | Optional | Whole number | The number planted beyond the seed transfer limit. Cannot exceed the Number planted. |

Silva does not record the climate based seed transfer (CBST) flag, the bid price per tree, or the stock type, container and age of a request. New stock is saved with `climate_based_seed_xfer_ind = 'N'`.

### 10.2 Seedlot and Request Validation

The lot number and request ID follow the RESULTS formats:

- A numeric lot number is a seedlot, padded with leading zeros to 5 digits (`123` is `00123`).
- A lot number starting with `V` is a veg lot, padded with trailing zeros to 5 characters (`V12` is `V1200`).
- A request ID is the sowing year, the org unit code, the request number and an optional item, which defaults to `A` (`2006DCR0001A`).

The lot, or the lot of the request, must:

- Exist in SPAR
- Have a species that is a Silva tree species
- Not already be used by another Planting Stock in the same Planting Unit. A request counts as its lot, so a seedlot cannot be entered once by seedlot number and once by request ID in the same unit. The same lot can be used in different units.

The Validate buttons look the lot or request up in SPAR (12.2) and display its species. The create activity endpoint validates every stock again.

### 10.3 Total Planted

Total planted is calculated separately for each Planting Unit.

It is the sum of Number planted across all Planting Stocks in that Planting Unit.

The activity records the total of all its Planting Units as its number planted (`activity_treatment_unit.act_planted_no`), for Planned and Completed activities.

### 10.4 Adding and Removing Planting Stocks

When a Planting Unit is initialized:

- One Planting Stock is displayed.
- The Planting Unit must always contain at least one Planting Stock.
- The initial Planting Stock cannot be removed while it is the only stock.

The user can select Add planting stock to add another Planting Stock.

When a Planting Unit contains more than one Planting Stock:

- A Remove planting stock button appears on every Planting Stock.
- The user can remove a Planting Stock.
- The last remaining Planting Stock cannot be removed.

---

## 11. Saving Planting Spatial Information

Planting does not use the activity-level spatial file upload; the endpoint rejects it for a Planting activity.

Instead, a map can be uploaded separately for each Planting Unit.

### 11.1 Validating a Planting Unit Map

Each map is validated as soon as the user selects it, before the activity is saved, with `POST /api/openings/{openingId}/activities/units/spatial/upload` (multipart/form-data, single `file` part, PostgreSQL mode only). Nothing is saved.

- Same checks, order and errors as the activity spatial upload (6.2, 6.3): empty or over 25 MB (400), virus scan (422), unknown opening (404), invalid GeoJSON/GML or not exactly one Polygon/MultiPolygon feature (400), within the Opening geometry with the same tolerance (400, `Planting unit geometry must be within the opening geometry (up to X m outside)`).
- Returns 202 with the unit geometry in EPSG:4326, its area in hectares and the Opening geometry, same body as the activity spatial upload.
- Overlaps between Planting Units (9.2) are not checked here; they are checked when the activity is saved.

### 11.2 Saving

When the Planting activity is saved:

1. Each Planting Unit's map is saved with the unit (`silva.planting_unit.geometry`).
2. Silva dissolves the Planting Unit polygons into their union. A MultiPolygon whose parts share an edge is not a valid geometry, so the units cannot be kept as separate parts of the activity geometry; the boundary of each unit stays with the unit.
3. The union is saved as the activity-level spatial data, with its area and perimeter. When no Planting Unit has a map, the activity has no spatial data.

### 11.3 Storage

- `silva.planting_unit` (migration `V4.0.15`) stores each unit with its position (`unit_seq_no`), planted area and optional polygon, for the planned (`results_ind = 'N'`) or actual (`'Y'`) set of the activity.
- `silva.planting_rslt` stores each stock, linked to its unit by `planting_unit_id`. Stock recorded by RESULTS has no unit. `plant_rslt_seq_no` numbers the stocks across all units of the activity.
- SPAR stays the system of record for seedlots and requests. The foreign key `pr_sparri_fk` to the local copy of `request_item` is dropped; lots and requests are verified through `SparProvider` instead (see the [Data Integration Matrix](architecture/data-integration-matrix.md)).

---

## 12. API Contract

`POST /api/openings/{openingId}/activities` (multipart/form-data, PostgreSQL mode only).

| Part | Requirement | Description |
|---|---|---|
| `data` | Required | JSON request body (below) |
| `file` | Optional | Spatial file, GeoJSON or GML, up to 25 MB. An empty file is ignored. Not allowed for Planting. |
| `unitFiles` | Optional, Planting only | Repeated part with the Planting Unit maps, GeoJSON or GML, up to 25 MB each. A unit references its map by position (`fileIndex`, starting at 0). Every uploaded map must be used by exactly one unit. |

The whole request can be up to 100 MB.

Request body fields:

| Field | Applies to | Notes |
|---|---|---|
| `status` | All | `PLANNED` or `COMPLETED`, required |
| `baseCode` | All | Required; a basic base or `PL` |
| `techniqueCode`, `methodCode` | All | Optional; must be in effect and form a valid combination with the base (4.3) |
| `objectiveCodes` | All | Optional, up to 5; must be in effect and valid for the base (4.3) |
| `fundingSourceCodes` | All | Required, 1 to 5; must be in effect and valid for the base (4.3) |
| `projectNumber`, `licenseeActivityId`, `comment` | All | Optional |
| `plannedDate`, `plannedArea` | Planned required; Completed optional | Planned date must be later than today; planned area greater than 0 |
| `plannedCost` | All | Optional, whole dollars |
| `completionDate`, `treatedArea` | Completed required; not allowed when Planned | Treated area greater than 0 |
| `actualCost` | Completed only | Optional, whole dollars |
| `plantingUnits` | `PL` only | Planting Units in display order (9, 10) |

Planting Unit and Planting Stock fields:

| Field | Notes |
|---|---|
| `plantingUnits[].plantedArea` | Required, greater than 0, one decimal |
| `plantingUnits[].fileIndex` | Optional, position of the unit map in `unitFiles` |
| `plantingUnits[].stocks[].method` | Required, `SEEDLOT` or `REQUEST_ID` |
| `plantingUnits[].stocks[].seedlotNumber` | Required when the method is `SEEDLOT`; not allowed otherwise |
| `plantingUnits[].stocks[].requestId` | Required when the method is `REQUEST_ID`; not allowed otherwise |
| `plantingUnits[].stocks[].numberPlanted` | Required, whole number |
| `plantingUnits[].stocks[].numberBeyondTransferLimit` | Optional, whole number |

The species is not sent; it comes from the lot in SPAR. Errors on units and stocks use the field path, for example `plantingUnits[1].stocks[0].seedlotNumber: seedlot 99999 was not found in SPAR`.

Responses: `201` created, `400` validation errors (each listed as `field: message`), `403` no allowed role for the opening's client (R, else O, else A holder of the primary tenure; see [OpeningClient.md](OpeningClient.md)), `404` opening not found, `422` file rejected by the virus scanner, `503` SPAR unavailable.

### 12.1 Activity Options

`GET /api/codes/silv-base/{baseCode}/activity-options` (PostgreSQL mode only) returns the options valid for a base, as defined by the xref tables in 4.3:

| Field | Description |
|---|---|
| `techniqueMethods` | Valid `{technique, method}` combinations; either side may be `null` |
| `objectives` | Objectives in effect for the base |
| `fundingSources` | Funding sources in effect for the base |

### 12.2 SPAR Lookups

Used by the Validate buttons of a Planting Stock (PostgreSQL mode only). Both apply the formats and rules of 10.2.

| Endpoint | Returns |
|---|---|
| `GET /api/spar/lots/{lotNumber}` | `lotNumber` (normalized), `lotType` (`SEEDLOT` or `VEG_LOT`), `speciesCode`, `speciesDescription` |
| `GET /api/spar/requests/{requestId}` | `requestId` (normalized, with the item), `lotNumber`, `lotType`, `speciesCode`, `speciesDescription` |

Responses: `200` found, `400` invalid format or no valid tree species, `404` not found in SPAR, `503` SPAR unavailable.

The SPAR adapter is chosen with `silva.integrations.spar.provider` (`SILVA_INTEGRATION_SPAR_PROVIDER`): `mock` (default) or `oracle`.

---

## 13. Information Still to Be Defined

The following items require further clarification or additional requirements:

- The requirements for Direct seeding
- The requirements for Native species planting
- Whether “Native Plants” and “Native species planting” refer to the same activity base
- Minimum values, decimal precision, and formatting rules for area, cost, and quantity fields
- The exact confirmation actions and outcomes for status-change and cancellation modals