import { Column, InlineNotification } from "@carbon/react";

type StepHeaderProps = {
  title: string;
  subtitle: string;
  showRequiredError?: boolean;
  onRequiredErrorDismiss?: () => void;
};

const StepHeader = ({ title, subtitle, showRequiredError, onRequiredErrorDismiss }: StepHeaderProps) => (
  <>
    <Column sm={4} md={8} lg={16}>
      <h2 className="default-heading-28px">{title}</h2>
      <p className="add-activity-step-subtitle">{subtitle}</p>
    </Column>
    {showRequiredError ? (
      <Column sm={4} md={8} lg={16}>
        <InlineNotification
          lowContrast
          kind="error"
          title="Required information is missing"
          subtitle="Complete the highlighted field to continue."
          onCloseButtonClick={onRequiredErrorDismiss}
        />
      </Column>
    ) : null}
  </>
);

export default StepHeader;
