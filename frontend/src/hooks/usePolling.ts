import { useEffect, useRef } from 'react'

/**
 * Runs an async callback immediately on mount and repeats on `intervalMs`.
 * Automatically pauses while the browser tab is hidden and catches up on focus.
 * Skips overlapping ticks if a previous request is still in flight.
 */
export function usePolling(
  callback: (options: { background: boolean }) => Promise<void> | void,
  intervalMs: number,
  enabled = true,
) {
  const callbackRef = useRef(callback)
  const inFlightRef = useRef(false)

  useEffect(() => {
    callbackRef.current = callback
  }, [callback])

  useEffect(() => {
    if (!enabled) return
    let cancelled = false

    const run = async (background: boolean) => {
      if (cancelled || inFlightRef.current) return
      inFlightRef.current = true
      try {
        await callbackRef.current({ background })
      } finally {
        inFlightRef.current = false
      }
    }

    void run(false)

    const timer = window.setInterval(() => {
      if (!document.hidden) {
        void run(true)
      }
    }, intervalMs)

    const handleVisibilityChange = () => {
      if (!document.hidden) {
        void run(true)
      }
    }

    document.addEventListener('visibilitychange', handleVisibilityChange)
    return () => {
      cancelled = true
      window.clearInterval(timer)
      document.removeEventListener('visibilitychange', handleVisibilityChange)
    }
  }, [intervalMs, enabled])
}
