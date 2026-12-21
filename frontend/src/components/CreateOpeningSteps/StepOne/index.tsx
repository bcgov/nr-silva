import { Column, Dropdown, DropdownSkeleton, Grid, Stack, TextInput } from "@carbon/react";
import { useAuth } from "@/contexts/AuthProvider";
import { useQuery } from "@tanstack/react-query";
import API from "@/services/API";
import { formatForestClient, getClientLocationLabel } from "@/utils/ForestClientUtils";
import { CreateOpeningFormType } from "@/screens/CreateOpening/definitions";
import SpatialFileUploader from "@/components/common/SpatialFileUploader";
import StatusTextInput from "@/components/common/StatusTextInput";
import { enforceDecimalInputOnKeyDown, enforceDecimalInputOnPaste } from "@/utils/InputUtils";

import RequiredLabel from "../../RequiredLabel";

type StepOneProps = {
  form: CreateOpeningFormType;
  setForm: React.Dispatch<React.SetStateAction<CreateOpeningFormType>>;
  uploadError?: string;
  onUploadErrorDismiss?: () => void;
  onFileAdded: (file: File) => void;
  isUploading: boolean;
}

const StepOne = ({
  form, setForm, uploadError, onUploadErrorDismiss, onFileAdded, isUploading,
}: StepOneProps) => {
  const { user } = useAuth();

  const userClientQuery = useQuery({
    queryKey: ["forest-clients", "search", user?.associatedClients],
    queryFn: () =>
      API.ForestClientEndpointService.searchByClientNumbers(
        user!.associatedClients,
        0,
        user!.associatedClients.length
      ),
    enabled: !!user?.associatedClients.length,
    select: (data) => data?.map((client) => ({
      id: client.clientNumber,
      label: formatForestClient(client),
    })) ?? [],
  });

  const handleClientChange = (selectedItem: { id: string; label: string } | null | undefined) => {
    setForm((prev) => ({
      ...prev,
      client: {
        ...prev.client,
        value: selectedItem?.id,
        isInvalid: false,
      },
    }));
  };

  const orgUnitQuery = useQuery({
    queryKey: ["codes", "org-units"],
    queryFn: () => API.CodesEndpointService.getOpeningOrgUnits(),
    select: (data) => data?.map((unit) => ({
      id: unit.code,
      label: getClientLocationLabel(unit),
    })) ?? [],
  });

  const categoryQuery = useQuery({
    queryKey: ["codes", "opening-categories"],
    queryFn: () => API.CodesEndpointService.getOpeningCategories(),
    select: (data) => data?.map((category) => ({
      id: category.code,
      label: getClientLocationLabel(category),
    })) ?? [],
  });


  const setFile = (value: File | undefined, isInvalid: boolean) => setForm((prev) => ({
    ...prev,
    file: { ...prev.file, value, validatedObj: undefined, isInvalid },
  }));

  return (
    <>
      <Column sm={4} md={8} lg={16}>
        <h2 className="default-heading-28px">Opening information</h2>
      </Column>

      <Column sm={4} md={8} lg={16}>
        <Stack gap={6}>

          <h3 className="default-heading-20px">Spatial information</h3>

          <SpatialFileUploader
            id="opening-map-file-drop-container"
            label="Upload opening map geometry"
            required
            file={form.file}
            onFileChange={setFile}
            onFileAdded={onFileAdded}
            isUploading={isUploading}
            uploadError={uploadError}
            onUploadErrorDismiss={onUploadErrorDismiss}
            invalidFileMessage="Remove or replace the invalid opening map"
            geojson={form.file?.validatedObj?.geoJson as GeoJSON.FeatureCollection ?? null}
          />

          {
            form.file?.validatedObj
              ? (
                <Grid className="default-sub-grid">
                  <Column sm={4} md={8} lg={8}>
                    <StatusTextInput
                      id="geometry-area-display-input"
                      status="readonly"
                      labelText="Geometry area (ha)"
                      value={form.file?.validatedObj?.geometryArea ?? ''}
                    />
                  </Column>
                  <Column sm={4} md={8} lg={8}>
                    <TextInput
                      id={form.openingGrossArea?.id ?? ''}
                      labelText={
                        <RequiredLabel id="opening-gross-area-label" htmlFor={form.openingGrossArea?.id ?? ''}>
                          Opening gross area (ha)
                        </RequiredLabel>
                      }
                      placeholder="Enter opening gross area"
                      defaultValue={form.openingGrossArea?.value ?? ''}
                      invalid={form.openingGrossArea?.isInvalid}
                      invalidText="Opening gross area is required and must be greater than zero"
                      onKeyDown={(e) => enforceDecimalInputOnKeyDown(e, 11, 4)}
                      onPaste={(e) => enforceDecimalInputOnPaste(e.currentTarget, e, 11, 4)}
                      onBlur={(e) =>
                        setForm((prev) => ({
                          ...prev,
                          openingGrossArea: {
                            ...prev.openingGrossArea,
                            value: e.target.value || undefined,
                          },
                        }))
                      }
                    />
                  </Column>
                  <Column sm={4} md={8} lg={8}>
                    <TextInput
                      id={form.maxAllowablePermAccess?.id ?? ''}
                      labelText={
                        <RequiredLabel id="max-allowable-perm-access-label" htmlFor={form.maxAllowablePermAccess?.id ?? ''}>
                          Maximum allowable permanent access (%)
                        </RequiredLabel>
                      }
                      placeholder="Enter percentage"
                      defaultValue={form.maxAllowablePermAccess?.value ?? ''}
                      invalid={form.maxAllowablePermAccess?.isInvalid}
                      invalidText="Must be between 0.0 and 99.9"
                      onKeyDown={(e) => enforceDecimalInputOnKeyDown(e, 2, 1)}
                      onPaste={(e) => enforceDecimalInputOnPaste(null, e, 2, 1)}
                      onBlur={(e) =>
                        setForm((prev) => ({
                          ...prev,
                          maxAllowablePermAccess: {
                            ...prev.maxAllowablePermAccess,
                            value: e.target.value || undefined,
                          },
                        }))
                      }
                    />
                  </Column>
                </Grid>
              )
              : null
          }
        </Stack>
      </Column>

      <Column sm={4} md={8} lg={16}>
        <Stack gap={6} className="general-info-container">
          <h3 className="default-heading-20px">General information</h3>

          <Grid className="default-sub-grid">
            <Column sm={4} md={8} lg={8}>
              {userClientQuery.isLoading ? (
                <DropdownSkeleton />
              ) : (
                <Dropdown
                  id={form.client?.id ?? ''}
                  titleText={
                    <RequiredLabel id="selected-client-label" htmlFor={form.client?.id ?? ''}>
                      Client
                    </RequiredLabel>
                  }
                  label="Choose an option"
                  items={userClientQuery.data ?? []}
                  selectedItem={userClientQuery.data?.find((item) => item.id === form.client?.value)}
                  itemToString={(item) => item?.label ?? ''}
                  onChange={({ selectedItem }) => handleClientChange(selectedItem)}
                  invalid={form.client?.isInvalid}
                  invalidText="Select a client"
                />
              )}
            </Column>


            <Column sm={4} md={8} lg={8}>
              {orgUnitQuery.isLoading ? (
                <DropdownSkeleton />
              ) : (
                <Dropdown
                  id={form.orgUnit?.id ?? ''}
                  titleText={
                    <RequiredLabel id="selected-org-unit-label" htmlFor={form.orgUnit?.id ?? ''}>
                      Org unit
                    </RequiredLabel>
                  }
                  label="Choose an option"
                  items={orgUnitQuery.data ?? []}
                  selectedItem={orgUnitQuery.data?.find((item) => item.id === form.orgUnit?.value)}
                  itemToString={(item) => item?.label ?? ''}
                  onChange={({ selectedItem }) =>
                    setForm((prev) => ({
                      ...prev,
                      orgUnit: {
                        ...prev.orgUnit,
                        value: selectedItem?.id ?? undefined,
                        isInvalid: false,
                      },
                    }))
                  }
                  invalid={form.orgUnit?.isInvalid}
                  invalidText="Select an org unit"
                />
              )}
            </Column>

            <Column sm={4} md={8} lg={8}>
              {categoryQuery.isLoading ? (
                <DropdownSkeleton />
              ) : (
                <Dropdown
                  id={form.category?.id ?? ''}
                  titleText={
                    <RequiredLabel id="selected-category-label" htmlFor={form.category?.id ?? ''}>
                      Opening category
                    </RequiredLabel>
                  }
                  label="Choose an option"
                  items={categoryQuery.data ?? []}
                  selectedItem={categoryQuery.data?.find((item) => item.id === form.category?.value)}
                  itemToString={(item) => item?.label ?? ''}
                  onChange={({ selectedItem }) =>
                    setForm((prev) => ({
                      ...prev,
                      category: {
                        ...prev.category,
                        value: selectedItem?.id ?? undefined,
                        isInvalid: false,
                      },
                    }))
                  }
                  invalid={form.category?.isInvalid}
                  invalidText="Select an opening category"
                />
              )}
            </Column>

            <Column sm={4} md={8} lg={8}>
              <TextInput
                id={form.licenseeOpeningId?.id ?? ''}
                name="licensee-opening-id"
                labelText="Licensee opening ID"
                placeholder="Enter licensee opening ID"
                defaultValue={form.licenseeOpeningId?.value ?? ''}
                invalid={form.licenseeOpeningId?.isInvalid}
                invalidText="Must be fewer than 30 characters"
                onBlur={(e) =>
                  setForm((prev) => ({
                    ...prev,
                    licenseeOpeningId: {
                      ...prev.licenseeOpeningId,
                      value: e.target.value || undefined,
                      isInvalid: false,
                    },
                  }))
                }
              />
            </Column>
          </Grid>
        </Stack>
      </Column>
    </>
  );
};

export default StepOne;
