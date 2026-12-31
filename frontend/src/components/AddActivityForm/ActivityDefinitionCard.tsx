import { Column, DefinitionTooltip } from "@carbon/react";
import { CardContainer, CardItem, CardTitle } from "@/components/Card";
import { useActivityOptions, useActivitySilvBaseCodes } from "@/hooks/useActivityCodes";
import { PLACE_HOLDER, UNIQUE_CHARACTERS_UNICODE } from "@/constants";
import { CodeDescriptionDto } from "@/services/OpenApi";
import { ActivityDefinitionType } from "@/screens/CreateActivity/definitions";
import { getActivityStatusLabel, getCodeLabel } from "@/screens/CreateActivity/utils";

import './styles.scss';

type ActivityDefinitionCardProps = {
  definition: ActivityDefinitionType;
};

/** A single objective reads "code - description"; several show codes with the description in a tooltip. */
const renderObjectives = (objectives: CodeDescriptionDto[], codes: string[]) => {
  if (codes.length === 0) return PLACE_HOLDER;
  if (codes.length === 1) return getCodeLabel(objectives, codes[0]);
  return (
    <span>
      {codes.map((code, index) => (
        <span key={code}>
          <DefinitionTooltip
            definition={objectives.find((item) => item.code === code)?.description ?? code}
            openOnHover
          >
            {code}
          </DefinitionTooltip>
          {index < codes.length - 1 ? ` ${UNIQUE_CHARACTERS_UNICODE.BULLET} ` : null}
        </span>
      ))}
    </span>
  );
};

/** Summary of the setup-modal choices shown above the wizard steps. */
const ActivityDefinitionCard = ({ definition }: ActivityDefinitionCardProps) => {
  const baseCodesQuery = useActivitySilvBaseCodes();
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
          <CardItem label="Objectives" showSkeleton={optionsQuery.isLoading}>
            {renderObjectives(optionsQuery.data?.objectives ?? [], definition.objectiveCodes)}
          </CardItem>
        </div>
      </Column>
    </CardContainer>
  );
};

export default ActivityDefinitionCard;
