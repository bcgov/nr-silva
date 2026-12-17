import { useQuery } from "@tanstack/react-query";
import API from "@/services/API";
import { NON_BASIC_SILV_BASE_CODES } from "@/screens/CreateActivity/constants";

/** Silviculture bases that can be created as basic activities (excludes disturbances and non-basic bases). */
export const useBasicSilvBaseCodes = () => useQuery({
  queryKey: ["codes", "silv-base", { effectiveOnly: true }],
  queryFn: () => API.CodesEndpointService.getSilvBaseCodes(true),
  select: (data) => data.filter((base) => base.code !== "DN" && !NON_BASIC_SILV_BASE_CODES.has(base.code ?? "")),
});

/** Technique/method combinations, objectives and funding sources valid for a base. */
export const useActivityOptions = (baseCode?: string) => useQuery({
  queryKey: ["codes", "silv-base", baseCode, "activity-options"],
  queryFn: () => API.ActivityEndpointService.getActivityOptions(baseCode!),
  enabled: !!baseCode,
});
