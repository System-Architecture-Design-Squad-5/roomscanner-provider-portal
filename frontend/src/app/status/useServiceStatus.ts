import { useCallback, useEffect, useState } from 'react'
import { ApiError, NetworkError } from '@/shared/http/errors'
import { PING_TARGETS, statusService, type PingResponse } from './statusService'

export type ServiceStatus =
  | { service: string; path: string; state: 'checking' }
  | { service: string; path: string; state: 'up'; ms: number; ping: PingResponse }
  | { service: string; path: string; state: 'down'; ms: number; reason: string }

function reasonOf(error: unknown): string {
  if (error instanceof ApiError) return `${error.status} ${error.code}`
  if (error instanceof NetworkError) return 'Gateway not reachable'
  return error instanceof Error ? error.message : 'Unknown error'
}

async function checkAll(): Promise<ServiceStatus[]> {
  return Promise.all(
    PING_TARGETS.map(async (t): Promise<ServiceStatus> => {
      const started = performance.now()
      try {
        const ping = await statusService.ping(t.path)
        return { ...t, state: 'up', ms: Math.round(performance.now() - started), ping }
      } catch (error) {
        const ms = Math.round(performance.now() - started)
        return { ...t, state: 'down', ms, reason: reasonOf(error) }
      }
    }),
  )
}

const checking = (): ServiceStatus[] => PING_TARGETS.map((t) => ({ ...t, state: 'checking' }))

/** Pings every service through the gateway, all at once. `refresh` runs the checks again. */
export function useServiceStatus() {
  const [statuses, setStatuses] = useState<ServiceStatus[]>(checking)

  useEffect(() => {
    let active = true
    void checkAll().then((results) => {
      if (active) setStatuses(results)
    })
    return () => {
      active = false
    }
  }, [])

  const refresh = useCallback(async () => {
    setStatuses(checking())
    setStatuses(await checkAll())
  }, [])

  return { statuses, refresh }
}
