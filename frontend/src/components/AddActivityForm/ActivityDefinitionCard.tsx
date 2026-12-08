import { Column } from "@carbon/react";
import { CardContainer, CardItem, CardTitle } from "@/components/Card";
import { useActivityOptions, useBasicSilvBaseCodes } from "@/hooks/useActivityCodes";
import { PLACE_HOLDER } from "@/constants";
import { ActivityDefinitionType } from "@/screens/CreateActivity/definitions";
import { getActivityStatusLabel, getCodeLabel } from "@/screens/CreateActivity/utils";

import './styles.scss';

type ActivityDefinitionCardProps = {
  definition: ActivityDefinitionType;
};

/** Summary of the setup-modal choices shown above the wizard steps. */
const ActivityDefinitionCard = ({ definition }: ActivityDefinitionCardProps) => {
  const baseCodesQuery = useBasicSilvBaseCodes();
  const optionsQuery = useActivityOptions(definition.baseCode);
  const combinations = optionsQuery.data?.techniqueMethods ?? [];

  return (
    <CardContainer className="activity-definition-card">
      <Column sm={4} md={8} lg={16}>
        <CardTitle title="Activity definition" />
      </Column>
      <Column sm={4} md={8} lg={16}>
        <div className="activity-definition-items">
          <CardItem label="Activity status">{getActivityStatusLabel(definition.status)}</CardItem>
          <CardItem label="Base" showSkeleton={baseCodesQuery.isLoading}>
            {getCodeLabel(baseCodesQuery.data, definition.baseCode)}
          </CardItem>
          <CardItem label="Technique" showSkeleton={optionsQuery.isLoading}>
            {getCodeLabel(combinations.map((c) => c.technique), definition.techniqueCode)}
          </CardItem>
          <CardItem label="Method" showSkeleton={optionsQuery.isLoading}>
            {getCodeLabel(combinations.map((c) => c.method), definition.methodCode)}
          </CardItem>
          <CardItem label="Objectives">
            {definition.objectiveCodes.length ? definition.objectiveCodes.join(', ') : PLACE_HOLDER}
          </CardItem>
        </div>
      </Column>
    </CardContainer>
  );
};

export default ActivityDefinitionCard;
