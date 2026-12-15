import Button from "../button/Button";
import useDialog from "./useDialog";
import type { ReactNode } from "react";

interface DialogProps {
  isOpen: boolean;
  onClose?: () => void;
  title?: string;
  message: string;
  confirmLabel?: string;
  onConfirm: () => void | Promise<void>;
  bodyTemplate?: ReactNode;
}

function Dialog({
  isOpen,
  onClose,
  title = "Confirmation",
  message,
  confirmLabel = "Confirm",
  onConfirm,
  bodyTemplate,
}: DialogProps) {

  const { handleClose } = useDialog({
    isOpen,
    onClose,
  });

  if (!isOpen) {
    return null;
  }

  function handleBackdropClick(event: React.MouseEvent<HTMLDivElement>) {
    if (event.target === event.currentTarget) {
      handleClose();
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50"
      onClick={handleBackdropClick}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="dialog-title"
        className="w-full max-w-md rounded-lg bg-white p-6 shadow-lg"
      >
        {/* Dialog Heading */}
        <h2
          id="dialog-title"
          className="mb-4 text-xl font-semibold text-gray-900"
        >
          {title}
        </h2>

        {/* Dialog Body */}
        <div className="mb-6 text-gray-600">
          {bodyTemplate || message}
        </div>

        {/* Dialog Actions */}
        <div className="flex justify-end gap-3">
          <Button
            text="Close"
            onPress={handleClose}
            variant="danger"
          />

          <Button
            text={confirmLabel}
            onPress={onConfirm}
            variant="primary"
          />
        </div>
      </div>
    </div>
  );
}

export default Dialog;