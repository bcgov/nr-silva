import { useEffect, useMemo, useRef, useState } from "react";
import { Button, Column, Grid, InlineNotification, Loading, Modal, ProgressIndicator, ProgressStep } from '@carbon/react';
import { generatePath, useBlocker, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import PageTitle from "@/components/PageTitle";
import AddActivityForm, { ActivityDefinitionCard } from "@/components/AddActivityForm";
import AddActivityModal from "@/components/Modals/AddActivityModal";
import LeavePageModal from "@/components/Modals/LeavePageModal";
import { useActivityOptions, useActivitySilvBaseCodes } from "@/hooks/useActivityCodes";
import API from "@/services/API";
import { ApiError } from "@/services/OpenApi";
import { PLACE_HOLDER } from "@/constants";
import { DEEP_LINK_PARAMS } from "@/constants/deepLinkConstants";
import { OPENING_DETAILS_PATH } from "@/routes/paths";
import { scrollToSection } from "@/utils/InputUtils";
import { showToast } from "@/utils/Toast";
import { ACTIVITY_STEPS, DefaultActivityForm, getAddActivityCrumbs } from "./constants";
import { ActivityDefinitionType, ActivityFormType } from "./definitions";
import {
  ACTIVITY_SPECIFICATIONS_FIELDS,
  buildActivityDefinitionParams,
  buildCreateActivityPayload,
  buildPlantingPayload,
  GENERAL_INFORMATION_FIELDS,
  getApiErrorMessage,
  hasActivityFormData,
  isPlantingBusy,
  isPlantingDefinition,
  parseActivityDefinitionParams,
  plantsTrees,
  REVIEW_FIELDS,
  validateActivityDefinition,
  validateActivityFields,
  validatePlantingUnits,
} from "./utils";

import "./styles.scss";

const STEP_FIELDS = [GENERAL_INFORMATION_FIELDS, ACTIVITY_SPECIFICATIONS_FIELDS, REVIEW_FIELDS];

const CreateActivity = () => {
  const { openingId } = useParams();
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const [searchParams, setSearchParams] = useSearchParams();

  const [form, setForm] = useState<ActivityFormType>(() => structuredClone(DefaultActivityForm));
  const [currentStep, setCurrentStep] = useState<number>(ACTIVITY_STEPS.generalInformation);
  const [showRequiredError, setShowRequiredError] = useState(false);
  const [uploadError, setUploadError] = useState<string>();
  const [warnText, setWarnText] = useState<string>();
  const [isEditModalOpen, setIsEditModalOpen] = useState(false);
  const [pendingDefinition, setPendingDefinition] = useState<ActivityDefinitionType>();
  const [isLeavePageModalOpen, setIsLeavePageModalOpen] = useState(false);
  const bypassBlockerRef = useRef(false);

  const parsedDefinition = useMemo(() => parseActivityDefinitionParams(searchParams), [searchParams]);
  const baseCodesQuery = useActivitySilvBaseCodes();
  const optionsQuery = useActivityOptions(parsedDefinition.baseCode);

  const isDefinitionLoading = baseCodesQuery.isLoading || (!!parsedDefinition.baseCode && optionsQuery.isLoading);
  const isDefinitionValid = !!parsedDefinition.status
    && !!baseCodesQuery.data
    && !!optionsQuery.data
    && Object.keys(validateActivityDefinition(
      parsedDefinition,
      optionsQuery.data,
      baseCodesQuery.data.map((base) => base.code).filter((code): code is string => !!code),
    )).length === 0;
  const definition = isDefinitionValid ? parsedDefinition as ActivityDefinitionType : undefined;

  const isDirty = hasActivityFormData(form);
  // Query-param changes (editing the definition) stay on this page, so only block leaving it.
  const blocker = useBlocker(({ currentLocation, nextLocation }) =>
    isDirty && !bypassBlockerRef.current && currentLocation.pathname !== nextLocation.pathname);

  const openingDetailsActivitiesPath = openingId
    ? `${generatePath(OPENING_DETAILS_PATH, { openingId })}?tab=activities`
    : OPENING_DETAILS_PATH;

  useEffect(() => {
    document.title = `Add Activity - Silva`;
    return () => {
      document.title = "Silva";
    };
  }, []);

  // Warns before closing or refreshing the browser while the steps contain information.
  useEffect(() => {
    if (!isDirty) return;
    const handleBeforeUnload = (event: BeforeUnloadEvent) => {
      event.preventDefault();
    };
    window.addEventListener('beforeunload', handleBeforeUnload);
    return () => window.removeEventListener('beforeunload', handleBeforeUnload);
  }, [isDirty]);

  const openingDetailsTombstoneQuery = useQuery({
    queryKey: ["openings", openingId, "tombstone"],
    queryFn: () => API.OpeningEndpointService.getOpeningTombstone(Number(openingId)),
    enabled: !!openingId,
    refetchOnMount: "always",
  });

  const fileMutation = useMutation({
    mutationFn: (file: Blob) => API.ActivityEndpointService.uploadActivitySpatial(Number(openingId), { file }),
    // Ignore results for files that were removed, replaced, or cleared by a form reset.
    onSuccess: (data, uploadedFile) => {
      setUploadError(undefined);
      setForm((f) => ({
        ...f,
        file: f.file?.value === uploadedFile ? { ...f.file, validatedObj: data, isInvalid: false } : f.file,
      }));
    },
    onError: (err, uploadedFile) => {
      const status = err instanceof ApiError ? err.status : 0;
      if (status === 401) return;
      setForm((f) => ({
        ...f,
        file: f.file?.value === uploadedFile ? { ...f.file, validatedObj: undefined, isInvalid: true } : f.file,
      }));
      setUploadError(getApiErrorMessage(err, 'File upload failed. Please try again.'));
    },
  });

  const createMutation = useMutation({
    mutationFn: (activityDefinition: ActivityDefinitionType) =>
      API.ActivityEndpointService.createActivity(Number(openingId), {
        data: buildCreateActivityPayload(activityDefinition, form),
        file: form.file?.value,
        unitFiles: buildPlantingPayload(activityDefinition, form.plantingUnits).unitFiles,
      }),
    onSuccess: async (res) => {
      bypassBlockerRef.current = true;
      showToast.success(`Activity ${res.activityId} created`);
      // Query keys use numeric opening IDs; refetchType 'all' also refreshes inactive queries
      // (global refetchOnMount is false, so they would otherwise stay stale after navigating back).
      const numericOpeningId = Number(openingId);
      await Promise.allSettled([
        queryClient.invalidateQueries({ queryKey: ['opening', numericOpeningId, 'activities'], refetchType: 'all' }),
        queryClient.invalidateQueries({ queryKey: ['opening', 'map', numericOpeningId], refetchType: 'all' }),
        // Tombstone keys use the route's string opening ID.
        queryClient.invalidateQueries({ queryKey: ['openings', openingId, 'tombstone'], refetchType: 'all' }),
      ]);
      const deepLink = res.activityId
        ? `${openingDetailsActivitiesPath}&${DEEP_LINK_PARAMS.activityId}=${res.activityId}`
        : openingDetailsActivitiesPath;
      void navigate(deepLink);
    },
    onError: (err) => {
      const status = err instanceof ApiError ? err.status : 0;
      if (status === 401) return;

      const message = getApiErrorMessage(err, 'Creation failed. Please try again.');
      let userMessage = message;
      if (status === 400) {
        userMessage = `Form validation failed: ${message}`;
      } else if (status === 403) {
        userMessage = 'Not authorized to create an activity for this opening.';
      } else if (status === 404) {
        userMessage = `Opening not found: ${message}`;
      } else if (status === 422) {
        userMessage = `File rejected: ${message}`;
      } else if (status >= 500) {
        userMessage = 'Server error. Please try again or contact support.';
      }

      setWarnText(userMessage);
      scrollToSection('add-activity-title-col');
    },
  });

  const leavePage = () => {
    bypassBlockerRef.current = true;
    void navigate(openingDetailsActivitiesPath);
  };

  const applyDefinition = (next: ActivityDefinitionType) => {
    setSearchParams(buildActivityDefinitionParams(next), { replace: true });
  };

  const resetAndApplyDefinition = (next: ActivityDefinitionType) => {
    fileMutation.reset();
    setForm(structuredClone(DefaultActivityForm));
    setCurrentStep(ACTIVITY_STEPS.generalInformation);
    setShowRequiredError(false);
    setUploadError(undefined);
    setWarnText(undefined);
    applyDefinition(next);
  };

  const handleDefinitionEdit = (next: ActivityDefinitionType) => {
    setIsEditModalOpen(false);
    const isResetRequired = next.status !== definition?.status || next.baseCode !== definition?.baseCode;
    if (isResetRequired && isDirty) {
      setPendingDefinition(next);
      return;
    }
    if (isResetRequired) {
      resetAndApplyDefinition(next);
      return;
    }
    if (
      definition
      && isPlantingDefinition(next)
      && !plantsTrees(definition)
      && plantsTrees(next)
      && currentStep > ACTIVITY_STEPS.activitySpecifications
    ) {
      const planting = validatePlantingUnits(
        next,
        form.plantingUnits ?? [],
        openingDetailsTombstoneQuery.data?.tombstone?.openingGrossArea,
      );
      if (planting.firstInvalidId) {
        setForm((prev) => ({ ...prev, plantingUnits: planting.units }));
        setCurrentStep(ACTIVITY_STEPS.activitySpecifications);
        setShowRequiredError(true);
        scrollToSection(planting.firstInvalidId);
      }
    }
    applyDefinition(next);
  };

  const handleConfirmDefinitionSwitch = () => {
    if (pendingDefinition) resetAndApplyDefinition(pendingDefinition);
    setPendingDefinition(undefined);
  };

  const goToStep = (step: number) => {
    setShowRequiredError(false);
    setCurrentStep(step);
    scrollToSection('add-activity-title-col');
  };

  const validateCurrentStep = () => {
    if (!definition) return false;
    const { isValid, form: validated, firstInvalidId } = validateActivityFields(
      definition,
      form,
      STEP_FIELDS[currentStep] ?? [],
      openingDetailsTombstoneQuery.data?.tombstone?.openingGrossArea,
    );
    setForm(validated);
    if (!isValid) {
      setShowRequiredError(true);
      scrollToSection(firstInvalidId);
    }
    return isValid;
  };

  const handleCancel = () => {
    if (isDirty) {
      setIsLeavePageModalOpen(true);
      return;
    }
    leavePage();
  };

  const handleLeaveConfirm = () => {
    setIsLeavePageModalOpen(false);
    if (blocker.state === 'blocked') {
      bypassBlockerRef.current = true;
      blocker.proceed?.();
      return;
    }
    leavePage();
  };

  const handleStay = () => {
    setIsLeavePageModalOpen(false);
    blocker.reset?.();
  };

  // A 401 settles the mutation before the token refresh retries it, so an unresolved file still counts as uploading.
  const isAwaitingFileResult = !!form.file?.value && !form.file.validatedObj && !form.file.isInvalid && !uploadError;
  const isUploading = fileMutation.isPending || isAwaitingFileResult || isPlantingBusy(form);
  const isLastStep = currentStep === ACTIVITY_STEPS.review;

  const handleNext = () => {
    if (isUploading || !validateCurrentStep()) return;
    goToStep(currentStep + 1);
  };

  const handleSubmit = () => {
    if (!definition || isUploading || createMutation.isPending) return;
    if (!validateCurrentStep()) return;
    setWarnText(undefined);
    createMutation.mutate(definition);
  };

  const tombstone = openingDetailsTombstoneQuery.data?.tombstone;

  return (
    <Grid className="default-grid add-activity-container-grid">
      <Column id="add-activity-title-col" sm={4} md={8} lg={16}>
        <PageTitle
          title="Add activity"
          subtitle={
            tombstone
              ? `Define activities for File ID ${tombstone.fileId ?? PLACE_HOLDER} and cut block ${tombstone.cutBlockID ?? PLACE_HOLDER}`
              : undefined
          }
          breadCrumbs={openingId ? getAddActivityCrumbs(openingId) : []}
        />
      </Column>

      {isDefinitionLoading ? (
        <Column sm={4} md={8} lg={16}>
          <Loading withOverlay={false} />
        </Column>
      ) : null}

      {definition ? (
        <>
          <Column sm={4} md={8} lg={16}>
            <ActivityDefinitionCard definition={definition} />
          </Column>

          <Column sm={4} md={8} lg={16}>
            <ProgressIndicator className="default-full-width-progress-indicator" currentIndex={currentStep}>
              <ProgressStep label="General information" description="Step 1" />
              <ProgressStep label="Activity specifications" description="Step 2" />
              <ProgressStep label="Review" description="Step 3" />
            </ProgressIndicator>
          </Column>

          {warnText ? (
            <Column sm={4} md={8} lg={16}>
              <InlineNotification
                lowContrast
                kind="error"
                title="Creation failure"
                subtitle={warnText}
                onCloseButtonClick={() => setWarnText(undefined)}
              />
            </Column>
          ) : null}

          <Column sm={4} md={8} lg={16} max={10}>
            <AddActivityForm
              openingId={Number(openingId)}
              step={currentStep}
              definition={definition}
              form={form}
              setForm={setForm}
              openingGrossArea={openingDetailsTombstoneQuery.data?.tombstone?.openingGrossArea}
              showRequiredError={showRequiredError}
              onRequiredErrorDismiss={() => setShowRequiredError(false)}
              uploadError={uploadError}
              onUploadErrorDismiss={() => setUploadError(undefined)}
              onFileAdded={(file) => { setUploadError(undefined); fileMutation.mutate(file); }}
              isUploading={isUploading}
              onEditDefinition={() => setIsEditModalOpen(true)}
              onEditStep={goToStep}
            />
          </Column>

          <Column sm={4} md={8} lg={16} xlg={12} max={10}>
            <Grid className="default-button-grid">
              <Column sm={4} md={4} lg={6} max={4} className="default-button-grid-column">
                {currentStep === ACTIVITY_STEPS.generalInformation ? (
                  <Button className="default-button" kind="secondary" onClick={handleCancel}>
                    Cancel
                  </Button>
                ) : (
                  <Button className="default-button" kind="secondary" onClick={() => goToStep(currentStep - 1)}>
                    Back
                  </Button>
                )}
              </Column>
              <Column sm={4} md={4} lg={6} max={4} className="default-button-grid-column">
                {isLastStep ? (
                  <Button
                    className="default-button"
                    kind="primary"
                    onClick={handleSubmit}
                    disabled={createMutation.isPending}
                    renderIcon={createMutation.isPending ? Loading : undefined}
                  >
                    Add activity
                  </Button>
                ) : (
                  <Button className="default-button" kind="primary" onClick={handleNext} disabled={isUploading}>
                    Next
                  </Button>
                )}
              </Column>
            </Grid>
          </Column>
        </>
      ) : null}

      {!isDefinitionLoading && !definition && openingId ? (
        <AddActivityModal
          open
          openingId={openingId}
          initialDefinition={parsedDefinition}
          onClose={leavePage}
          onSubmit={resetAndApplyDefinition}
        />
      ) : null}

      {definition && openingId ? (
        <AddActivityModal
          open={isEditModalOpen}
          openingId={openingId}
          initialDefinition={definition}
          submitText="Update activity"
          onClose={() => setIsEditModalOpen(false)}
          onSubmit={handleDefinitionEdit}
        />
      ) : null}

      <LeavePageModal
        open={isLeavePageModalOpen || blocker.state === 'blocked'}
        helperTop="Add activity"
        onRequestClose={handleStay}
        onLeave={handleLeaveConfirm}
        onStay={handleStay}
      />

      <Modal
        open={!!pendingDefinition}
        className="default-confirm-switch-modal"
        modalHeading="Change activity definition?"
        primaryButtonText="Proceed"
        secondaryButtonText="Cancel"
        onRequestSubmit={handleConfirmDefinitionSwitch}
        onRequestClose={() => setPendingDefinition(undefined)}
        onSecondarySubmit={() => setPendingDefinition(undefined)}
        size="sm"
      >
        <p>
          Switching activity status or base will clear all information entered in the steps.
          Are you sure you want to continue?
        </p>
      </Modal>
      <Modal
        open={createMutation.isPending}
        passiveModal
        preventCloseOnClickOutside
        size="xs"
        modalHeading="Adding activity"
        aria-label="Adding activity"
        className="add-activity-loading-modal"
        onRequestClose={() => undefined}
      >
        <div className="add-activity-loading-content">
          <Loading withOverlay={false} />
          <h3 className="default-heading-20px">Adding activity</h3>
          <p className="add-activity-loading-subtitle">
            This can take a few seconds. Please don&apos;t close or refresh this page.
          </p>
        </div>
      </Modal>
    </Grid>
  );
};

export default CreateActivity;
