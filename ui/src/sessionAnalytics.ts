// Exercises are often ticked off just after the session is stopped.
export const COMPLETION_GRACE_MS = 2 * 60 * 1000

type Sample = { timestamp: number; bpm: number }

export type SessionInput = {
  startTime: number
  endTime?: number | null
  avgBpm?: number | null
  minBpm?: number | null
  maxBpm?: number | null
  samples: Sample[]
}

type Completable = { id: string; completedAtTimestamp?: number | null }

export type CompletedItem<E extends Completable> = { exercise: E; dayTitle: string }

export type ExerciseWindow<E extends Completable> = CompletedItem<E> & {
  minutesIntoSession: number
  windowMinutes: number
  avgBpm: number | null
  peakBpm: number | null
}

export type SessionStats<E extends Completable> = {
  durationMin: number | null
  peakBpm: number | null
  peakAtMin: number | null
  driftBpm: number | null
  paceMinPerExercise: number | null
  windows: ExerciseWindow<E>[]
}

function sessionEnd(session: SessionInput) {
  const lastSample = session.samples.reduce((latest, sample) => Math.max(latest, sample.timestamp), 0)
  return session.endTime ?? (lastSample || session.startTime)
}

function mean(values: number[]) {
  return values.reduce((sum, value) => sum + value, 0) / values.length
}

export function matchCompletions<E extends Completable>(
  plan: { days: { dayTitle: string; exercises: E[] }[] } | null | undefined,
  session: SessionInput,
): CompletedItem<E>[] {
  const end = sessionEnd(session)
  return (plan?.days ?? [])
    .flatMap((day) => day.exercises.map((exercise) => ({ exercise, dayTitle: day.dayTitle })))
    .filter(({ exercise }) => exercise.completedAtTimestamp != null && exercise.completedAtTimestamp >= session.startTime && exercise.completedAtTimestamp <= end + COMPLETION_GRACE_MS)
    .sort((left, right) => left.exercise.completedAtTimestamp! - right.exercise.completedAtTimestamp!)
}

export function computeSessionStats<E extends Completable>(session: SessionInput, completed: CompletedItem<E>[]): SessionStats<E> {
  const samples = [...session.samples].sort((left, right) => left.timestamp - right.timestamp)
  const bpms = samples.map((sample) => sample.bpm)
  const end = sessionEnd(session)
  const peakBpm = bpms.length ? Math.max(...bpms) : session.maxBpm ?? null
  const peakSample = samples.find((sample) => sample.bpm === peakBpm)

  // Compares the first and last thirds, so very short recordings are skipped.
  let driftBpm: number | null = null
  if (samples.length >= 6) {
    const third = Math.floor(samples.length / 3)
    driftBpm = Math.round(mean(bpms.slice(-third)) - mean(bpms.slice(0, third)))
  }

  // Each exercise is credited with the heart rate since the previous completion.
  let previous = session.startTime
  const windows = completed.map((item) => {
    const completedAt = item.exercise.completedAtTimestamp!
    const inWindow = samples.filter((sample) => sample.timestamp > previous && sample.timestamp <= completedAt).map((sample) => sample.bpm)
    const window: ExerciseWindow<E> = {
      ...item,
      minutesIntoSession: (completedAt - session.startTime) / 60000,
      windowMinutes: (completedAt - previous) / 60000,
      avgBpm: inWindow.length ? Math.round(mean(inWindow)) : null,
      peakBpm: inWindow.length ? Math.max(...inWindow) : null,
    }
    previous = completedAt
    return window
  })

  const lastWindow = windows[windows.length - 1]
  return {
    durationMin: end > session.startTime ? (end - session.startTime) / 60000 : null,
    peakBpm,
    peakAtMin: peakSample ? (peakSample.timestamp - session.startTime) / 60000 : null,
    driftBpm,
    paceMinPerExercise: lastWindow ? lastWindow.minutesIntoSession / windows.length : null,
    windows,
  }
}

export type SessionAnalysis = {
  sessionId: string
  summary: string
  workouts: { position: number; exerciseId: string; name: string; analysis: string }[]
  model: string
  generatedAt: number
}
