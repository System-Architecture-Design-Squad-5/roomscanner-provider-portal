import type { ButtonHTMLAttributes, ReactNode } from 'react'
import useButton from './useButton'

interface ButtonProps {
  text: string
  onPress: () => void | Promise<void>
  isDisabled?: boolean
  variant?: 'primary' | 'danger'
}

/** Default UI for useButton. Restyle with className, or build your own markup on useButton. */
function Button({ text, onPress, isDisabled = false, variant = 'primary' }: ButtonProps) {
  const {
    isLoading,
    isDisabled: disabled,
    handlePress,
  } = useButton({
    onPress,
    isDisabled,
  })

  const variants = {
    primary: 'bg-green-600 hover:bg-green-700',
    danger: 'bg-red-600 hover:bg-red-700',
  }

  return (
    <button
      onClick={handlePress}
      disabled={disabled}
      className={`
        px-4 py-2 rounded-md text-white font-medium
        transition-colors
        ${variants[variant]}
        ${disabled ? 'opacity-50 cursor-not-allowed' : ''}
      `}
    >
      {isLoading ? (
        <span className="inline-block w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
      ) : (
        text
      )}
    </button>
  )
}

export default Button
