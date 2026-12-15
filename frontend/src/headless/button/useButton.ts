import { useState } from "react";

interface UseButtonProps {
  onPress: () => void | Promise<void>;
  isDisabled?: boolean;
}

function useButton({ onPress, isDisabled = false }: UseButtonProps) {
  const [isLoading, setIsLoading] = useState(false);

  async function handlePress() {
    if (isDisabled || isLoading) {
      return;
    }

    try {
      setIsLoading(true);
      await onPress();
    } finally {
      setIsLoading(false);
    }
  }

  return {
    isLoading,
    isDisabled: isDisabled || isLoading,
    handlePress,
  };
}

export default useButton;