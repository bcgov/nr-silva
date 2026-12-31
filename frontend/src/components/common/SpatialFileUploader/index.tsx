import { useState } from "react";
import { FileUploaderDropContainer, InlineNotification, Stack } from "@carbon/react";
import RequiredLabel from "@/components/RequiredLabel";
import { MapPreviewType } from "@/components/MapPreview";
import SpatialFilePreview from "@/components/common/SpatialFilePreview";
import FormInputType from "@/types/FormInputType";

import './styles.scss';

export const MAX_FILE_MB = 25;
export const MAX_FILE_SIZE = MAX_FILE_MB * 1024 * 1024;
export const ACCEPTED_FILE_TYPES = [".geojson", ".gml", "application/geo+json", "application/gml+xml"];

const validateFile = (file: File) => {
  if (file.size > MAX_FILE_SIZE) return `"${file.name}" exceeds ${MAX_FILE_MB} MB.`;
  const name = file.name.toLowerCase();
  if (![".geojson", ".gml", ".json"].some((ext) => name.endsWith(ext))) {
    return "File not supported. Please upload a valid file type: GeoJSON, GML.";
  }
  return null;
};

type SpatialFileUploaderProps = {
  /** Drop container id; also prefixes the label and helper text ids. */
  id: string;
  label: string;
  required?: boolean;
  file?: FormInputType<File> & { validatedObj?: unknown };
  /** Stores the selected file, clearing any previous validation result. */
  onFileChange: (value: File | undefined, isInvalid: boolean) => void;
  onFileAdded: (file: File) => void;
  isUploading: boolean;
  uploadError?: string;
  onUploadErrorDismiss?: () => void;
  infoMessage?: string;
  invalidFileMessage: string;
  geojson?: GeoJSON.FeatureCollection | null;
  openingGeojson?: GeoJSON.FeatureCollection | null;
  mapType?: MapPreviewType;
};

/** Spatial file drop zone that turns into the uploaded file and its map preview once a file is chosen. */
const SpatialFileUploader = ({
  id,
  label,
  required = false,
  file,
  onFileChange,
  onFileAdded,
  isUploading,
  uploadError,
  onUploadErrorDismiss,
  infoMessage,
  invalidFileMessage,
  geojson,
  openingGeojson,
  mapType,
}: SpatialFileUploaderProps) => {
  const [fileError, setFileError] = useState<string | null>(null);
  const labelId = `${id}-label`;
  const helpId = `${id}-help`;

  const handleAddFile = (addedFiles: File[]) => {
    setFileError(null);
    const added = addedFiles?.[0];
    if (!added) return;

    const error = validateFile(added);
    if (error) {
      onFileChange(undefined, true);
      setFileError(error);
      return;
    }

    onFileChange(added, false);
    onFileAdded(added);
  };

  const handleDismiss = () => {
    setFileError(null);
    onUploadErrorDismiss?.();
  };

  const handleDelete = () => {
    handleDismiss();
    onFileChange(undefined, false);
  };

  const isMissing = required && !!file?.isInvalid && !file?.value;
  // Stays invalid after the upload notification is dismissed, until the file is removed or replaced.
  const isFileInvalid = !isUploading && (!!uploadError || !!file?.isInvalid);

  return (
    <Stack gap={6} className="spatial-file-uploader">
      {uploadError || fileError || isMissing ? (
        <InlineNotification
          kind="error"
          lowContrast
          title={uploadError ? "File upload failed" : fileError ? "Invalid file" : "File is required"}
          subtitle={uploadError || fileError || label}
          onCloseButtonClick={handleDismiss}
        />
      ) : null}

      <div className="spatial-file-uploader__title">
        {required ? (
          <RequiredLabel id={labelId} htmlFor={id}>{label}</RequiredLabel>
        ) : (
          <label id={labelId} htmlFor={id} className="default-label">{label}</label>
        )}
        <p id={helpId} className="spatial-file-uploader__help">Supported file types are .GeoJSON and .GML</p>
      </div>

      {infoMessage && !file?.value ? (
        <InlineNotification
          kind="info"
          lowContrast
          hideCloseButton
          subtitle={infoMessage}
        />
      ) : null}

      {file?.value ? (
        <SpatialFilePreview
          fileName={file.value.name}
          isUploading={isUploading}
          onDelete={handleDelete}
          invalid={isFileInvalid}
          errorSubject={uploadError || (isFileInvalid ? invalidFileMessage : undefined)}
          geojson={geojson}
          openingGeojson={openingGeojson}
          mapType={mapType}
        />
      ) : (
        <FileUploaderDropContainer
          id={id}
          accept={ACCEPTED_FILE_TYPES}
          multiple={false}
          disabled={isUploading}
          labelText={`Drag and drop the map file here or click to upload (max ${MAX_FILE_MB} MB)`}
          onAddFiles={(_evt, { addedFiles }) => handleAddFile(addedFiles)}
          aria-labelledby={labelId}
          aria-describedby={helpId}
          maxFileSize={MAX_FILE_SIZE}
        />
      )}
    </Stack>
  );
};

export default SpatialFileUploader;
