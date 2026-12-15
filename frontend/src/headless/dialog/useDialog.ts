import { useEffect } from "react";

interface UseDialogProps {
  isOpen: boolean;
  onClose?: () => void;
}

function useDialog({ isOpen, onClose }: UseDialogProps) {

  function handleClose() {
    if (onClose) {
      onClose();
    }
  }

  useEffect(() => {
    if (!isOpen) return;

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === "Escape") {
        handleClose();
      }
    }

    window.addEventListener("keydown", handleKeyDown);

    return () => {
      window.removeEventListener("keydown", handleKeyDown);
    };
  }, [isOpen, onClose]);

  return {
    handleClose,
  };
}

export default useDialog;