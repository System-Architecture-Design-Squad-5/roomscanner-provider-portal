import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { Button } from '.'

function deferred() {
  let resolve!: () => void
  const promise = new Promise<void>((r) => (resolve = r))
  return { promise, resolve }
}

describe('Button', () => {
  it('calls onPress', async () => {
    const onPress = vi.fn()
    render(<Button onPress={onPress}>Save</Button>)

    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    expect(onPress).toHaveBeenCalledOnce()
  })

  it('blocks a second press while the first one is still running', async () => {
    const call = deferred()
    const onPress = vi.fn(() => call.promise)
    render(
      <Button onPress={onPress} loadingText="Saving…">
        Save
      </Button>,
    )
    const button = screen.getByRole('button')

    await userEvent.click(button)
    await userEvent.click(button)

    expect(onPress).toHaveBeenCalledOnce()
    expect(button).toHaveAttribute('aria-busy', 'true')
    expect(button).toHaveTextContent('Saving…')

    call.resolve()
    await vi.waitFor(() => expect(button).toHaveAttribute('aria-busy', 'false'))
    await userEvent.click(button)
    expect(onPress).toHaveBeenCalledTimes(2)
  })

  it('does nothing when disabled or loading', async () => {
    const onPress = vi.fn()
    const { rerender } = render(
      <Button onPress={onPress} disabled>
        Save
      </Button>,
    )
    await userEvent.click(screen.getByRole('button'))

    rerender(
      <Button onPress={onPress} loading>
        Save
      </Button>,
    )
    await userEvent.click(screen.getByRole('button'))

    expect(onPress).not.toHaveBeenCalled()
  })

  it('ends loading when the action fails', async () => {
    const error = new Error('boom')
    const onPress = vi.fn(() => Promise.reject(error))
    const logError = vi.spyOn(console, 'error').mockImplementation(() => {})
    render(<Button onPress={onPress}>Save</Button>)

    await userEvent.click(screen.getByRole('button'))

    await vi.waitFor(() => expect(screen.getByRole('button')).toHaveAttribute('aria-busy', 'false'))
    expect(logError).toHaveBeenCalledWith('Button action failed', error)
  })
})
