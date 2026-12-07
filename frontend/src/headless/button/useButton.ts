import { useCallback, useEffect, useRef, useState, type MouseEvent } from 'react'

export interface UseButtonOptions {
  /** Click handler. If it returns a promise, the button stays loading until it settles. */
  onPress?: (event: MouseEvent<HTMLButtonElement>) => unknown
  disabled?: boolean
  /** Loading controlled by the caller (e.g. a form that is submitting). */
  loading?: boolean
}

/**
 * Headless Button behaviour: pressed, disabled, loading. While loading, further presses are
 * ignored, so a double click cannot submit twice. Works with any markup: spread `buttonProps`
 * on a <button>.
 */
export function useButton({ onPress, disabled = false, loading = false }: UseButtonOptions) {
  const [pending, setPending] = useState(false)
  // A ref, not state: two clicks in the same frame both see the old state.
  const busy = useRef(false)
  const mounted = useRef(true)

  useEffect(() => {
    mounted.current = true
    return () => {
      mounted.current = false
    }
  }, [])

  const isLoading = loading || pending
  const isDisabled = disabled

  const onClick = useCallback(
    async (event: MouseEvent<HTMLButtonElement>) => {
      if (isDisabled || isLoading || busy.current || !onPress) return
      const result = onPress(event)
      if (!(result instanceof Promise)) return
      busy.current = true
      setPending(true)
      try {
        await result
      } catch {
        // The caller's hook shows the error; the button only cares that the call ended.
      } finally {
        busy.current = false
        if (mounted.current) setPending(false)
      }
    },
    [isDisabled, isLoading, onPress],
  )

  return {
    isLoading,
    isDisabled,
    buttonProps: {
      onClick,
      disabled: isDisabled,
      'aria-disabled': isDisabled || isLoading,
      'aria-busy': isLoading,
    },
  }
}
