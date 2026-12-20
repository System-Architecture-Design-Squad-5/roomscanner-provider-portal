import { useId, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes } from 'react'
import './form.css'

interface FieldProps {
  label: string
  error?: string
}

interface ShellProps extends FieldProps {
  id: string
  children: ReactNode
}

function Field({ id, label, error, children }: ShellProps) {
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      {children}
      {/* Always rendered, so screen readers announce a message when it appears. */}
      <span id={`${id}-error`} className="field__error" aria-live="polite">
        {error}
      </span>
    </div>
  )
}

const errorProps = (id: string, error?: string) => ({
  id,
  'aria-invalid': Boolean(error),
  'aria-describedby': error ? `${id}-error` : undefined,
})

export function TextField({
  label,
  error,
  ...input
}: FieldProps & InputHTMLAttributes<HTMLInputElement>) {
  const id = useId()
  return (
    <Field id={id} label={label} error={error}>
      <input {...input} {...errorProps(id, error)} />
    </Field>
  )
}

export function SelectField({
  label,
  error,
  children,
  ...select
}: FieldProps & SelectHTMLAttributes<HTMLSelectElement>) {
  const id = useId()
  return (
    <Field id={id} label={label} error={error}>
      <select {...select} {...errorProps(id, error)}>
        {children}
      </select>
    </Field>
  )
}
