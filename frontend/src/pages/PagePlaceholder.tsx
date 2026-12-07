import type { ReactNode } from 'react'

interface Props {
  title: string
  /** Requirement IDs this page implements, e.g. ['PP-BOOK-S01']. */
  requirements: string[]
  /** Module folder under src/modules/ that will hold its hook and service. */
  module: string
  children?: ReactNode
}

/** Temporary body for pages that are not built yet. Delete once every page is real. */
export function PagePlaceholder({ title, requirements, module, children }: Props) {
  return (
    <section className="page">
      <h1>{title}</h1>
      <p className="page__placeholder">
        Not built yet. Module: <code>src/modules/{module}/</code> · {requirements.join(', ')}
      </p>
      {children}
    </section>
  )
}
