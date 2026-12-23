import { useEffect, useRef, useState } from "react";

interface ImageItem {
  file: File;
  previewUrl: string;
}

interface UseImageUploaderProps {
  maxImage: number;
  maxFileSize: number;
  onUpload: (files: File[]) => void | Promise<void>;
  disabled?: boolean;
}

function useImageUploader({
  maxImage,
  maxFileSize,
  onUpload,
  disabled = false,
}: UseImageUploaderProps) {

  const [images, setImages] = useState<ImageItem[]>([]);
  const [error, setError] = useState("");
  const [isUploading, setIsUploading] = useState(false);

  const imagesRef = useRef(images);
  imagesRef.current = images;

  // Clean up preview URLs when the component unmounts
  useEffect(() => {
    return () => {
      imagesRef.current.forEach((image) => {
        URL.revokeObjectURL(image.previewUrl);
      });
    };
  }, []);

  function handleFileChange(files: FileList | null) {
    if (!files || disabled || isUploading) return;

    setError("");

    const newImages: ImageItem[] = [];

    for (const file of Array.from(files)) {

      if (images.length + newImages.length >= maxImage) {
        setError(`You can only upload up to ${maxImage} images.`);
        break;
      }

      if (!file.type.startsWith("image/")) {
        setError("Only image files are allowed.");
        continue;
      }

      if (file.size > maxFileSize) {
        setError(`${file.name} exceeds the maximum file size.`);
        continue;
      }

      newImages.push({
        file,
        previewUrl: URL.createObjectURL(file),
      });
    }

    setImages((previous) => [...previous, ...newImages]);
  }

  function removeImage(index: number) {
    if (disabled || isUploading) return;

    setImages((previous) => {
      URL.revokeObjectURL(previous[index].previewUrl);

      return previous.filter((_, i) => i !== index);
    });
  }

  async function handleUpload() {
    if (disabled || isUploading || images.length === 0) return;

    try {
      setIsUploading(true);
      setError("");

      await onUpload(images.map((image) => image.file));

    } catch {
      setError("Upload failed. Please try again.");
    } finally {
      setIsUploading(false);
    }
  }

  return {
    images,
    error,
    isUploading,
    handleFileChange,
    removeImage,
    handleUpload,
  };
}

export default useImageUploader;
