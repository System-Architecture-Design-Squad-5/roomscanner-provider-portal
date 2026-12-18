import Button from "../button/Button";
import useImageUploader from "./useImageUploader";

interface ImageUploaderProps {
  maxImage: number;
  maxFileSize: number;
  onUpload: (files: File[]) => void | Promise<void>;
  inputId?: string;
  inputClassName?: string;
  disabled?: boolean;
}

function ImageUploader({
  maxImage,
  maxFileSize,
  onUpload,
  inputId,
  inputClassName = "",
  disabled = false,
}: ImageUploaderProps) {

  const {
    images,
    error,
    isUploading,
    handleFileChange,
    removeImage,
    handleUpload,
  } = useImageUploader({
    maxImage,
    maxFileSize,
    onUpload,
    disabled,
  });

  return (
    <div className="w-full space-y-4">

      {/* File Selection */}
      <input
        id={inputId}
        className={inputClassName}
        type="file"
        accept="image/*"
        multiple
        disabled={disabled || isUploading}
        onChange={(event) => {
          handleFileChange(event.target.files);
          event.target.value = "";
        }}
      />

      {/* Image Previews */}
      <div className="flex flex-wrap gap-4">

        {images.map((image, index) => (
          <div key={image.previewUrl} className="relative">

            <img
              src={image.previewUrl}
              alt={`Preview ${index + 1}`}
              className="h-24 w-24 rounded-md object-cover"
            />

            <button
              type="button"
              onClick={() => removeImage(index)}
              disabled={disabled || isUploading}
              className="absolute -right-2 -top-2 rounded-full bg-red-600 px-2 py-1 text-xs text-white"
            >
              X
            </button>

          </div>
        ))}

      </div>

      {/* Image Count */}
      <p className="text-sm text-gray-500">
        {images.length} / {maxImage} images selected
      </p>

      {/* Error Message */}
      {error && (
        <p className="text-sm text-red-600">
          {error}
        </p>
      )}

      {/* Upload Button */}
      <Button
        text="Upload Images"
        onPress={handleUpload}
        isDisabled={disabled || isUploading || images.length === 0}
      />

    </div>
  );
}

export default ImageUploader;