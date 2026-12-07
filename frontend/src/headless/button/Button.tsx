import type { ButtonHTMLAttributes, ReactNode } from 'react'
import { useButton, type UseButtonOptions } from './useButton'

export interface ButtonProps
  extends UseButtonOptions, Omit<ButtonHTMLAttributes<HTMLButtonElement>, 'onClick' | 'disabled'> {
  variant?: 'primary' | 'secondary' | 'danger'
  /** Shown instead of children while loading. Defaults to the children. */
  loadingText?: ReactNode
}

/** Default UI for useButton. Restyle with className, or build your own markup on useButton. */
export function Button({
  onPress,
  disabled,
  loading,
  variant = 'primary',
  loadingText,
  type = 'button',
  className,
  children,
  ...rest
}: ButtonProps) {
  const { isLoading, buttonProps } = useButton({ onPress, disabled, loading })
  const classes = ['btn', `btn--${variant}`, isLoading && 'btn--loading', className]
    .filter(Boolean)
    .join(' ')

  return (
    <button {...rest} {...buttonProps} type={type} className={classes}>
      {isLoading && <span className="btn__spinner" aria-hidden="true" />}
      {isLoading && loadingText ? loadingText : children}
    </button>
  )
}
