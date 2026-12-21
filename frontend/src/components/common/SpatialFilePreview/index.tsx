import { FileUploaderItem, InlineLoading, SkeletonPlaceholder } from "@carbon/react";
import MapPreview, { MapPreviewType } from "@/components/MapPreview";

import './styles.scss';

type SpatialFilePreviewProps = {
  fileName: string;
  isUploading?: boolean;
  isComplete?: boolean;
  invalid?: boolean;
  errorSubject?: string;
  onDelete?: () => void;
  geojson?: GeoJSON.FeatureCollection | null;
  openingGeojson?: GeoJSON.FeatureCollection | null;
  mapType?: MapPreviewType;
};

/** Uploaded spatial file row with its map preview, or a loading placeholder while the file is validated. */
const SpatialFilePreview = ({
  fileName,
  isUploading = false,
  isComplete = false,
  invalid = false,
  errorSubject,
  onDelete,
  geojson,
  openingGeojson,
  mapType,
}: SpatialFilePreviewProps) => {
  const status = isUploading ? "uploading" : isComplete ? "complete" : "edit";

  return (
    <div className="spatial-file-preview">
      <FileUploaderItem
        className="default-file-uploader-item"
        name={fileName}
        status={status}
        onDelete={onDelete}
        invalid={invalid}
        errorSubject={errorSubject}
      />
      {isUploading ? (
        <div className="spatial-file-preview__map">
          <InlineLoading description="Validating file…" status="active" />
          <SkeletonPlaceholder className="spatial-file-preview__skeleton" />
        </div>
      ) : null}
      {!isUploading && geojson ? (
        <div className="spatial-file-preview__map">
          <MapPreview geojson={geojson} openingGeojson={openingGeojson} mapType={mapType} />
        </div>
      ) : null}
    </div>
  );
};

export default SpatialFilePreview;
