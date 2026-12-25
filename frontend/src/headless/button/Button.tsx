import type { ButtonHTMLAttributes, ReactNode } from 'react'
import useButton from './useButton'

export interface ButtonProps extends Omit<
  ButtonHTMLAttributes<HTMLButtonElement>,
  'onClick' | 'disabled' | 'children'
> {
  text?: string
  children?: ReactNode
  onPress: () => unknown | Promise<unknown>
  isDisabled?: boolean
  disabled?: boolean
  loading?: boolean
  loadingText?: string
  variant?: 'primary' | 'secondary' | 'danger'
}

/** Default UI for useButton. Restyle with className, or build your own markup on useButton. */
function Button({
  text,
  children,
  onPress,
  isDisabled = false,
  disabled = false,
  loading = false,
  loadingText,
  variant = 'primary',
  className = '',
  type = 'button',
  ...buttonProps
}: ButtonProps) {
  const {
    isLoading,
    isDisabled: effectiveDisabled,
    handlePress,
  } = useButton({
    onPress,
    isDisabled: isDisabled || disabled || loading,
  })

  const variants = {
    primary: 'bg-green-600 hover:bg-green-700',
    secondary: 'bg-gray-600 hover:bg-gray-700',
    danger: 'bg-red-600 hover:bg-red-700',
  }

  return (
    <button
      {...buttonProps}
      type={type}
      onClick={handlePress}
      disabled={effectiveDisabled}
      className={`
        px-4 py-2 rounded-md text-white font-medium
        transition-colors
        ${variants[variant]}
        ${effectiveDisabled ? 'opacity-50 cursor-not-allowed' : ''}
        ${className}
      `}
      aria-busy={isLoading || loading}
    >
      {isLoading || loading ? (
        loadingText ? (
          loadingText
        ) : (
          <span className="inline-block w-4 h-4 border-2 border-white border-t-transparent rounded-full animate-spin" />
        )
      ) : (
        (text ?? children)
      )}
    </button>
  )
}

export default Button
