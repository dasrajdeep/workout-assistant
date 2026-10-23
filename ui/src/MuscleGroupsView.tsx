import { Check, Dumbbell, LoaderCircle, RefreshCw, WifiOff } from 'lucide-react'
import { REGIONS, categorizeWorkouts } from './muscleGroups'
import type { PlanLike } from './muscleGroups'

type Props = {
  plan: PlanLike | null | undefined
  loading: boolean
  error: string
  onRetry: () => void
}

function shortDay(dayTitle: string) {
  return dayTitle.split(':')[0]
}

export default function MuscleGroupsView({ plan, loading, error, onRetry }: Props) {
  const hasExercises = plan?.days.some((day) => day.exercises.length > 0) ?? false

  if (!hasExercises) {
    return (
      <section className="panel mg-empty">
        <span className="empty-icon large">{loading ? <LoaderCircle size={22} className="spin" /> : error ? <WifiOff size={21} /> : <Dumbbell size={21} />}</span>
        <h3>{loading ? 'Loading your data' : error ? 'Service unavailable' : 'No exercises to categorize'}</h3>
        <p>{loading ? 'Connecting to your training workspace.' : 'Once a workout plan is synced from the mobile app, its exercises will be grouped by the muscles they train.'}</p>
        {error && <button className="outline-button" onClick={onRetry}><RefreshCw size={14} /> Retry</button>}
      </section>
    )
  }

  const { groups, uncategorized } = categorizeWorkouts(plan)
  const trainedGroups = groups.filter((group) => group.placements.length > 0)
  const untrainedGroups = groups.filter((group) => group.placements.length === 0)
  const maxSets = Math.max(...groups.map((group) => group.directSets), 1)
  const exerciseCount = plan!.days.reduce((total, day) => total + day.exercises.length, 0)

  return (
    <>
      <section className="panel mg-balance">
        <div className="panel-header">
          <div>
            <div className="panel-kicker">TRAINING BALANCE</div>
            <h2>Sets per muscle group</h2>
            <p className="panel-description">{exerciseCount} exercises across {trainedGroups.length} of {groups.length} muscle groups. Bars count sets where the muscle is the main target.</p>
          </div>
        </div>
        <div className="mg-bars">
          {groups.map((group) => (
            <div className={`mg-bar-row ${group.placements.length === 0 ? 'untrained' : ''}`} key={group.name}>
              <span className="mg-bar-label"><span className="mg-dot" style={{ background: group.color }} />{group.name}</span>
              <span className="mg-bar-track"><span className="mg-bar-fill" style={{ width: `${(group.directSets / maxSets) * 100}%`, background: group.color }} /></span>
              <span className="mg-bar-value">
                {group.placements.length === 0 ? 'Not in plan' : <><strong>{group.directSets}</strong> sets</>}
              </span>
            </div>
          ))}
        </div>
        {untrainedGroups.length > 0 && (
          <div className="mg-gap-note">
            <strong>Not covered:</strong> {untrainedGroups.map((group) => group.name).join(', ')}
          </div>
        )}
      </section>

      {REGIONS.map((region) => {
        const regionGroups = trainedGroups.filter((group) => group.region === region)
        if (regionGroups.length === 0) return null
        return (
          <section className="mg-region" key={region} aria-label={region}>
            <div className="mg-region-title"><span>{region.toUpperCase()}</span></div>
            <div className="mg-card-grid">
              {regionGroups.map((group) => (
                <article className="panel mg-card" key={group.name} style={{ borderTopColor: group.color }}>
                  <header className="mg-card-head">
                    <h3><span className="mg-dot" style={{ background: group.color }} />{group.name}</h3>
                    <span className="mg-card-count">{group.placements.length} {group.placements.length === 1 ? 'exercise' : 'exercises'}</span>
                  </header>
                  <ul className="mg-exercises">
                    {group.placements.map((placement) => (
                      <li className="mg-exercise" key={`${placement.dayTitle}-${placement.exercise.id}`}>
                        <span className={`exercise-check ${placement.exercise.isCompleted ? 'done' : ''}`}>{placement.exercise.isCompleted && <Check size={13} />}</span>
                        <div className="mg-exercise-copy">
                          <strong>{placement.exercise.name}</strong>
                          <span>{shortDay(placement.dayTitle)} · {placement.exercise.sets} × {placement.exercise.reps} · {placement.exercise.equipment}</span>
                        </div>
                        <span className={`mg-role ${placement.role}`}>{placement.role === 'primary' ? 'Primary' : 'Assists'}</span>
                      </li>
                    ))}
                  </ul>
                </article>
              ))}
            </div>
          </section>
        )
      })}

      {uncategorized.length > 0 && (
        <section className="mg-region" aria-label="Uncategorized">
          <div className="mg-region-title"><span>UNCATEGORIZED</span></div>
          <article className="panel mg-card">
            <ul className="mg-exercises">
              {uncategorized.map((placement) => (
                <li className="mg-exercise" key={`${placement.dayTitle}-${placement.exercise.id}`}>
                  <div className="mg-exercise-copy">
                    <strong>{placement.exercise.name}</strong>
                    <span>{shortDay(placement.dayTitle)} · {placement.exercise.sets} × {placement.exercise.reps} · {placement.exercise.equipment}</span>
                  </div>
                </li>
              ))}
            </ul>
          </article>
        </section>
      )}
    </>
  )
}
