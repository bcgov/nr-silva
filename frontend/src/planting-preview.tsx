// TEMPORARY design-review harness; delete after review.
import React, { useState } from "react";
import "./index.css";
import "./styles/theme.scss";
import "./styles/default-components.scss";
import { ClassPrefix, Column, Grid } from "@carbon/react";
import { createRoot } from "react-dom/client";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { CARBON_CLASS_PREFIX } from "./constants";
import AddActivityForm from "./components/AddActivityForm";
import { ACTIVITY_STEPS, DefaultActivityForm } from "./screens/CreateActivity/constants";
import { ActivityFormType } from "./screens/CreateActivity/definitions";
import { CreatePlantingStockDto } from "./services/OpenApi";

const step = new URLSearchParams(window.location.search).get("step") === "review"
  ? ACTIVITY_STEPS.review
  : ACTIVITY_STEPS.activitySpecifications;
const invalid = new URLSearchParams(window.location.search).has("invalid");

const initial = structuredClone(DefaultActivityForm) as ActivityFormType;
const [unit] = initial.plantingUnits!;
const base = unit!.stocks[0]!;
unit!.plantedArea = { value: "45.8", isInvalid: invalid };
unit!.stocks = [
  {
    ...base, key: "a",
    method: { value: CreatePlantingStockDto.method.SEEDLOT },
    seedlotNumber: { value: "63155", isInvalid: invalid },
    lookup: invalid ? { input: "63155", status: "error", error: "Seedlot 63155 not found in SPAR" }
      : { input: "63155", status: "found", lot: { lotNumber: "63155", lotType: "SEEDLOT", speciesCode: "AC", speciesDescription: "Poplar" } },
    numberPlanted: { value: "20" }, numberBeyondTransferLimit: { value: "10" },
  },
  {
    ...base, key: "b",
    method: { value: CreatePlantingStockDto.method.REQUEST_ID },
    requestId: { value: "2006DCR0001A" },
    lookup: { input: "2006DCR0001A", status: "found", lot: { lotNumber: "63155", lotType: "SEEDLOT", speciesCode: "AC", speciesDescription: "Poplar" } },
    numberPlanted: { value: "20" },
  },
  { ...base, key: "c" },
];

const Preview = () => {
  const [form, setForm] = useState<ActivityFormType>(initial);
  return (
    <Grid className="default-grid add-activity-container-grid">
      <Column sm={4} md={8} lg={16} xlg={12} max={8}>
        <AddActivityForm
          openingId={1} step={step}
          definition={{ status: "PLANNED", baseCode: "PL", techniqueCode: "FP", methodCode: "BROOT", objectiveCodes: [] }}
          form={form} setForm={setForm} openingGrossArea={79.4}
          onFileAdded={() => undefined} isUploading={false}
          onEditDefinition={() => undefined} onEditStep={() => undefined}
        />
      </Column>
    </Grid>
  );
};

createRoot(document.getElementById("root")!).render(
  <ClassPrefix prefix={CARBON_CLASS_PREFIX}>
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <Preview />
    </QueryClientProvider>
  </ClassPrefix>,
);
