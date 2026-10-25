import { useEffect, useRef, useState } from 'react'
import {
  Activity,
  ArrowDownRight,
  ArrowUpRight,
  BarChart3,
  Check,
  ChevronDown,
  Clock3,
  Dumbbell,
  HeartPulse,
  LayoutDashboard,
  LoaderCircle,
  LogOut,
  RefreshCw,
  Settings2,
  Sparkles,
  Target,
  WifiOff,
} from 'lucide-react'
import {
  CartesianGrid,
  Line,
  LineChart,
  ReferenceLine,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import MuscleGroupsView from './MuscleGroupsView'
import InsightsView from './InsightsView'
import type { AnalyticsResult } from './InsightsView'
import { computeSessionStats, matchCompletions } from './sessionAnalytics'
import type { ExerciseWindow, SessionAnalysis, SessionStats } from './sessionAnalytics'

type Exercise = {
  id: string
  name: string
  sets: string
  reps: string
  equipment: string
  notes?: string
  isCompleted?: boolean
  completedAtTimestamp?: number | null
}

type WorkoutDay = {
  id: string
  dayTitle: string
  focus?: string
  exercises: Exercise[]
}

type WorkoutPlan = {
  title: string
  subtitle?: string
  coachTips?: string
  days: WorkoutDay[]
}

type Equipment = {
  hasResistanceBands: boolean
  hasBaseBar: boolean
  hasBaseBlocks: boolean
}

type ServiceState = {
  status: string
  serverTimestamp: number
  workoutPlan?: WorkoutPlan | null
  equipmentConfig?: Equipment | null
  daysPerWeek?: number | null
  resetDayOfWeek?: string | null
}

type TrainingSession = {
  id: string
  startTime: number
  endTime?: number | null
  avgBpm?: number | null
  maxBpm?: number | null
  minBpm?: number | null
  sampleCount: number
  createdAt: number
  samples: HeartRateSample[]
}

type HeartRateSample = {
  timestamp: number
  bpm: number
}

type GoogleProfile = {
  email: string
  name: string
  picture: string
}

type GoogleCredentialResponse = { credential: string }

declare global {
  interface Window {
    google?: {
      accounts: {
        id: {
          initialize: (options: { client_id: string; callback: (response: GoogleCredentialResponse) => void }) => void
          renderButton: (parent: HTMLElement, options: Record<string, string | number | boolean>) => void
          disableAutoSelect: () => void
        }
      }
    }
  }
}

type View = 'Overview' | 'Workout plan' | 'Muscle groups' | 'Sessions' | 'Insights' | 'Equipment'

// An empty value means same origin, which is how the production build reaches the API.
const apiBase = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8000').replace(/\/$/, '')
const googleClientId = import.meta.env.VITE_GOOGLE_CLIENT_ID
let googleIdentityInitialized = false
const views: { name: View; icon: typeof LayoutDashboard }[] = [
  { name: 'Overview', icon: LayoutDashboard },
  { name: 'Workout plan', icon: Dumbbell },
  { name: 'Muscle groups', icon: Target },
  { name: 'Sessions', icon: BarChart3 },
  { name: 'Insights', icon: Sparkles },
  { name: 'Equipment', icon: Settings2 },
]

function dateLabel(timestamp: number) {
  return new Intl.DateTimeFormat(undefined, { weekday: 'short', month: 'short', day: 'numeric' }).format(new Date(timestamp))
}

function timeLabel(timestamp: number) {
  return new Intl.DateTimeFormat(undefined, { hour: 'numeric', minute: '2-digit' }).format(new Date(timestamp))
}

function durationLabel(session: TrainingSession) {
  if (!session.endTime) return 'In progress'
  const minutes = Math.max(0, Math.round((session.endTime - session.startTime) / 60000))
  return `${Math.floor(minutes / 60)}h ${minutes % 60}m`
}

function App() {
  const [view, setView] = useState<View>('Overview')
  const [profile, setProfile] = useState<GoogleProfile | null>(null)
  const [authToken, setAuthToken] = useState('')
  const [authError, setAuthError] = useState('')
  const [signingIn, setSigningIn] = useState(false)
  const googleButtonRef = useRef<HTMLDivElement>(null)
  const [serviceState, setServiceState] = useState<ServiceState | null>(null)
  const [sessions, setSessions] = useState<TrainingSession[]>([])
  const [selectedSessionId, setSelectedSessionId] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [updatedAt, setUpdatedAt] = useState<number | null>(null)
  const [analytics, setAnalytics] = useState<AnalyticsResult | null>(null)
  const [analyticsRunning, setAnalyticsRunning] = useState(false)
  const [analyticsError, setAnalyticsError] = useState('')
  const [sessionAnalyses, setSessionAnalyses] = useState<Record<string, SessionAnalysis>>({})
  const [sessionAnalysisRunning, setSessionAnalysisRunning] = useState('')
  const [sessionAnalysisError, setSessionAnalysisError] = useState<{ id: string; message: string } | null>(null)

  async function loadData(token: string) {
    setLoading(true)
    setError('')
    try {
      const headers = { Authorization: `Bearer ${token}` }
      const [stateResponse, sessionsResponse] = await Promise.all([
        fetch(`${apiBase}/api/state`, { headers }),
        fetch(`${apiBase}/api/sessions`, { headers }),
      ])
      if (!stateResponse.ok || !sessionsResponse.ok) {
        throw new Error(`Service returned ${stateResponse.status || sessionsResponse.status}`)
      }
      const [nextState, nextSessions] = await Promise.all([
        stateResponse.json() as Promise<ServiceState>,
        sessionsResponse.json() as Promise<TrainingSession[]>,
      ])
      setServiceState(nextState)
      setSessions(nextSessions)
      setSelectedSessionId('')
      setUpdatedAt(Date.now())
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Unable to reach the workout service')
      setServiceState(null)
      setSessions([])
    } finally {
      setLoading(false)
    }
  }

  async function runSessionAnalysis(sessionId: string) {
    setSessionAnalysisRunning(sessionId)
    setSessionAnalysisError(null)
    try {
      const response = await fetch(`${apiBase}/api/analytics/session`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${authToken}`, 'Content-Type': 'application/json' },
        body: JSON.stringify({ sessionId }),
      })
      if (response.status === 401) throw new Error('Your Google sign-in has expired. Sign out and sign in again.')
      if (!response.ok) {
        const body = await response.json().catch(() => null) as { detail?: unknown } | null
        throw new Error(typeof body?.detail === 'string' ? body.detail : `Analysis failed (HTTP ${response.status}).`)
      }
      const result = await response.json() as SessionAnalysis
      setSessionAnalyses((current) => ({ ...current, [sessionId]: result }))
    } catch (cause) {
      setSessionAnalysisError({ id: sessionId, message: cause instanceof Error ? cause.message : 'Unable to analyse this session.' })
    } finally {
      setSessionAnalysisRunning('')
    }
  }

  async function runAnalytics(question: string) {
    setAnalyticsRunning(true)
    setAnalyticsError('')
    try {
      const response = await fetch(`${apiBase}/api/analytics`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${authToken}`, 'Content-Type': 'application/json' },
        body: JSON.stringify({ question: question.trim() || null }),
      })
      if (response.status === 401) throw new Error('Your Google sign-in has expired. Sign out and sign in again.')
      if (!response.ok) {
        const body = await response.json().catch(() => null) as { detail?: unknown } | null
        throw new Error(typeof body?.detail === 'string' ? body.detail : `Analytics failed (HTTP ${response.status}).`)
      }
      setAnalytics(await response.json() as AnalyticsResult)
    } catch (cause) {
      setAnalyticsError(cause instanceof Error ? cause.message : 'Unable to run the analysis.')
    } finally {
      setAnalyticsRunning(false)
    }
  }

  useEffect(() => {
    if (!googleClientId) {
      setAuthError('Google sign-in is not configured. Set VITE_GOOGLE_CLIENT_ID for this web app.')
      return
    }

    let retryTimer = 0
    let disposed = false
    const initializeGoogleSignIn = () => {
      if (disposed) return
      if (!window.google || !googleButtonRef.current) {
        retryTimer = window.setTimeout(initializeGoogleSignIn, 100)
        return
      }

      if (!googleIdentityInitialized) {
        window.google.accounts.id.initialize({
          client_id: googleClientId,
          callback: async ({ credential }) => {
            setSigningIn(true)
            setAuthError('')
            try {
              const response = await fetch(`${apiBase}/api/auth/me`, {
                headers: { Authorization: `Bearer ${credential}` },
              })
              if (!response.ok) throw new Error('Google sign-in could not be verified by the service.')
              const signedInProfile = await response.json() as GoogleProfile
              setProfile(signedInProfile)
              setAuthToken(credential)
              await loadData(credential)
            } catch (cause) {
              setAuthError(cause instanceof Error ? cause.message : 'Unable to sign in. Please try again.')
            } finally {
              setSigningIn(false)
            }
          },
        })
        googleIdentityInitialized = true
      }
      if (googleButtonRef.current.childElementCount === 0) {
        window.google.accounts.id.renderButton(googleButtonRef.current, {
          type: 'standard',
          theme: 'outline',
          size: 'large',
          text: 'signin_with',
          shape: 'rect',
          logo_alignment: 'left',
          width: 300,
        })
      }
    }

    initializeGoogleSignIn()
    return () => {
      disposed = true
      window.clearTimeout(retryTimer)
    }
  }, [])

  const plan = serviceState?.workoutPlan
  const exerciseList = plan?.days.flatMap((day) => day.exercises) ?? []
  const completedExercises = exerciseList.filter((exercise) => exercise.isCompleted).length
  const latestSession = sessions[0]
  const selectedSession = sessions.find((session) => session.id === selectedSessionId) ?? sessions[0]
  const heartRateSamples = [...(selectedSession?.samples ?? [])].sort((left, right) => left.timestamp - right.timestamp)
  const sessionStatsById = new Map(sessions.map((session) => [session.id, computeSessionStats(session, matchCompletions(plan, session))]))
  const selectedStats = selectedSession ? sessionStatsById.get(selectedSession.id) ?? null : null
  const completedDuringSession = selectedStats?.windows ?? []
  const averageBpm = sessions.length
    ? Math.round(sessions.reduce((sum, session) => sum + (session.avgBpm ?? 0), 0) / sessions.filter((session) => session.avgBpm != null).length) || null
    : null
  const weeklyActivity = Array.from({ length: 7 }, (_, index) => {
    const day = new Date()
    day.setHours(0, 0, 0, 0)
    day.setDate(day.getDate() - (6 - index))
    return sessions.filter((session) => {
      const sessionDay = new Date(session.startTime)
      sessionDay.setHours(0, 0, 0, 0)
      return sessionDay.getTime() === day.getTime()
    }).length
  })
  const maxActivity = Math.max(...weeklyActivity, 1)

  function signOut() {
    window.google?.accounts.id.disableAutoSelect()
    setAuthToken('')
    setProfile(null)
    setServiceState(null)
    setSessions([])
    setError('')
    setUpdatedAt(null)
    setAnalytics(null)
    setAnalyticsError('')
    setSessionAnalyses({})
    setSessionAnalysisError(null)
  }

  if (!profile || !authToken) {
    return <main className="auth-page"><section className="auth-panel"><a className="brand auth-brand" href="#signin" aria-label="MyWorkout sign in"><span className="brand-mark"><Activity size={20} strokeWidth={2.5} /></span><span className="brand-name">MyWorkout</span></a><h1>Sign in</h1><div className="auth-action"><div ref={googleButtonRef} className="google-button-slot" />{signingIn && <span className="auth-progress"><LoaderCircle size={14} className="spin" /> Verifying your Google account</span>}{authError && <p className="auth-error" role="alert">{authError}</p>}</div></section></main>
  }

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <a className="brand" href="#overview" onClick={() => setView('Overview')} aria-label="MyWorkout dashboard home">
          <span className="brand-mark"><Activity size={20} strokeWidth={2.5} /></span>
          <span className="brand-name">MyWorkout</span>
        </a>
        <nav className="nav-list" aria-label="Main navigation">
          {views.map(({ name, icon: Icon }) => (
            <button className={`nav-item ${view === name ? 'active' : ''}`} key={name} onClick={() => setView(name)}>
              <Icon size={17} strokeWidth={1.9} />
              <span>{name}</span>
              {name === 'Sessions' && sessions.length > 0 && <span className="nav-count">{sessions.length}</span>}
            </button>
          ))}
        </nav>
        <div className="sidebar-bottom">
          <div className="sync-card">
            <div className="sync-card-top"><span className={`sync-dot ${error ? 'offline' : ''}`} />{error ? 'Service offline' : 'Service connected'}</div>
            <p>{updatedAt ? `Last checked ${timeLabel(updatedAt)}` : 'Waiting for first sync'}</p>
            <button className="sync-link" onClick={() => void loadData(authToken)} disabled={loading}>
              <RefreshCw size={13} className={loading ? 'spin' : ''} /> Refresh data
            </button>
          </div>
          <div className="profile-row">
            {profile.picture ? <img className="avatar profile-image" src={profile.picture} alt="" /> : <div className="avatar">{profile.email.slice(0, 1).toUpperCase()}</div>}
            <div className="profile-copy"><strong>{profile.email}</strong><span>{profile.name || 'Google account'}</span></div>
            <button className="signout-button" title="Sign out" aria-label="Sign out" onClick={signOut}><LogOut size={15} /></button>
          </div>
        </div>
      </aside>

      <main className="main-area">
        <header className="topbar">
          <h1 className="topbar-title">{view}</h1>
          <div className="topbar-right">
            <span className={`connection-pill ${error ? 'disconnected' : ''}`}><span className="status-dot" />{error ? 'Disconnected' : 'Live connection'}</span>
            <button className="icon-button" title="Refresh data" aria-label="Refresh data" onClick={() => void loadData(authToken)} disabled={loading}><RefreshCw size={17} className={loading ? 'spin' : ''} /></button>
            {profile.picture ? <img className="top-avatar profile-image" src={profile.picture} alt="" /> : <div className="top-avatar">{profile.email.slice(0, 1).toUpperCase()}</div>}
          </div>
        </header>

        <div className="page-content">
          {error && <div className="error-banner"><WifiOff size={17} /><span><strong>Can’t reach the service.</strong> {error}. Check that the API is running at {apiBase}.</span><button onClick={() => void loadData(authToken)}>Try again</button></div>}

          {view === 'Overview' && <>
            <section className="stat-grid" aria-label="Training statistics">
              <StatCard label="SESSIONS LOGGED" value={String(sessions.length).padStart(2, '0')} icon={<Activity size={17} />} />
              <StatCard label="THIS WEEK" value={String(weeklyActivity.reduce((sum, count) => sum + count, 0)).padStart(2, '0')} icon={<BarChart3 size={17} />} />
              <StatCard label="AVG. HEART RATE" value={averageBpm ? `${averageBpm}` : '--'} suffix={averageBpm ? 'BPM' : ''} icon={<HeartPulse size={17} />} />
              <StatCard label="PLAN COMPLETION" value={exerciseList.length ? `${Math.round((completedExercises / exerciseList.length) * 100)}%` : '--'} note={exerciseList.length ? `${completedExercises} of ${exerciseList.length} exercises done` : undefined} icon={<Check size={17} />} />
            </section>

            <section className="overview-grid">
              <div className="panel activity-panel">
                <div className="panel-header"><div><div className="panel-kicker">CONSISTENCY</div><h2>This week</h2></div><span className="panel-range">LAST 7 DAYS <ChevronDown size={13} /></span></div>
                <div className="activity-chart">
                  {weeklyActivity.map((count, index) => <div className="chart-column" key={index}><div className="bar-track"><div className={`activity-bar ${count ? 'has-activity' : ''}`} style={{ height: `${count ? Math.max(26, (count / maxActivity) * 100) : 8}%` }} title={`${count} session${count === 1 ? '' : 's'}`} /></div><span>{new Intl.DateTimeFormat(undefined, { weekday: 'narrow' }).format(new Date(Date.now() - (6 - index) * 86400000))}</span></div>)}
                </div>
              </div>
              <div className="panel latest-panel">
                <div className="panel-header"><div><div className="panel-kicker">MOST RECENT</div><h2>Last session</h2></div><button className="text-link" onClick={() => setView('Sessions')}>All sessions <ArrowUpRight size={14} /></button></div>
                {latestSession ? <div className="latest-content">
                  <div className="session-date-block"><strong>{dateLabel(latestSession.startTime).split(',')[1]?.trim() ?? dateLabel(latestSession.startTime)}</strong><span>{dateLabel(latestSession.startTime).split(',')[0]}</span></div>
                  <div className="session-main"><strong>Training session</strong><span><Clock3 size={13} /> {timeLabel(latestSession.startTime)} · {durationLabel(latestSession)}</span></div>
                  <div className="session-metrics"><div><strong>{latestSession.avgBpm ?? '--'}</strong><span>AVG BPM</span></div><div><strong>{latestSession.maxBpm ?? '--'}</strong><span>PEAK BPM</span></div><div><strong>{latestSession.sampleCount}</strong><span>SAMPLES</span></div></div>
                </div> : <EmptyInline icon={<HeartPulse size={19} />} title="No sessions yet" />}
              </div>
            </section>

            <section className="panel plan-panel">
              <div className="panel-header"><div><div className="panel-kicker">YOUR ROUTINE</div><h2>{plan?.title ?? 'Workout plan'}</h2></div><button className="outline-button" onClick={() => setView('Workout plan')}>View plan <ArrowUpRight size={15} /></button></div>
              {plan?.days.length ? <div className="day-strip">{plan.days.slice(0, 4).map((day, index) => <div className="day-item" key={day.id}><span className="day-index">0{index + 1}</span><div className="day-info"><strong>{day.dayTitle}</strong><span>{day.focus || `${day.exercises.length} exercises`}</span></div><span className="day-exercise-count">{day.exercises.length} <span>moves</span></span></div>)}</div> : <div className="plan-empty"><div className="empty-icon"><Dumbbell size={19} /></div><div><strong>Nothing scheduled yet</strong></div></div>}
              {plan?.coachTips && <div className="coach-tip"><Sparkles size={15} /><span>{plan.coachTips}</span></div>}
            </section>
          </>}

          {view === 'Workout plan' && <section className="panel detail-panel">
            {plan ? <><div className="detail-intro"><h2>{plan.title}</h2><p>{plan.subtitle}</p><div className="program-meta"><span><Activity size={15} /> {serviceState?.daysPerWeek ?? 3} days per week</span><span><RefreshCw size={14} /> Reset day: {serviceState?.resetDayOfWeek ?? 'Monday'}</span></div></div>
              {plan.days.map((day, index) => <div className="workout-day" key={day.id}><div className="workout-day-heading"><span className="day-index">0{index + 1}</span><div><h3>{day.dayTitle}</h3><p>{day.focus || 'Training day'}</p></div><span className="day-exercise-count">{day.exercises.length} <span>exercises</span></span></div><div className="exercise-list">{day.exercises.map((exercise) => <div className="exercise-row" key={exercise.id}><span className={`exercise-check ${exercise.isCompleted ? 'done' : ''}`}>{exercise.isCompleted && <Check size={13} />}</span><div className="exercise-copy"><strong>{exercise.name}</strong><span>{exercise.equipment}{exercise.notes ? ` · ${exercise.notes}` : ''}</span></div><span className="exercise-prescription">{exercise.sets} <i>×</i> {exercise.reps}</span></div>)}</div></div>)}</> : <EmptyState loading={loading} error={error} title="No workout plan found" onRetry={() => void loadData(authToken)} />}
          </section>}

          {view === 'Sessions' && <section className="panel table-panel"><div className="panel-header"><div><div className="panel-kicker">TRAINING HISTORY</div><h2>All sessions <span className="heading-count">{sessions.length}</span></h2></div></div>{sessions.length ? <><div className="hr-chart-header"><div><div className="panel-kicker">HEART RATE TIMELINE</div><h3>{selectedSession ? dateLabel(selectedSession.startTime) : 'Select a session'}</h3></div><label className="session-picker"><span>SESSION</span><select value={selectedSession?.id ?? ''} onChange={(event) => setSelectedSessionId(event.target.value)} aria-label="Choose a session to graph">{sessions.map((session) => <option key={session.id} value={session.id}>{dateLabel(session.startTime)} · {timeLabel(session.startTime)}</option>)}</select></label></div>{heartRateSamples.length ? <><div className="hr-chart"><ResponsiveContainer width="100%" height="100%"><LineChart data={heartRateSamples} margin={{ top: 12, right: 15, bottom: 2, left: 0 }}><CartesianGrid stroke="#eeeeee" vertical={false} /><XAxis dataKey="timestamp" type="number" domain={['dataMin', 'dataMax']} tickFormatter={(timestamp: number) => timeLabel(timestamp)} tick={{ fill: '#989898', fontSize: 9 }} axisLine={false} tickLine={false} minTickGap={35} /><YAxis domain={['dataMin - 8', 'dataMax + 8']} tick={{ fill: '#989898', fontSize: 9 }} axisLine={false} tickLine={false} width={36} /><Tooltip labelFormatter={(timestamp) => timeLabel(Number(timestamp))} formatter={(value) => [`${value} bpm`, 'Heart rate']} contentStyle={{ border: '1px solid #e7e7e7', borderRadius: 5, fontSize: 11 }} /><ReferenceLine y={selectedSession?.avgBpm ?? undefined} stroke="#c58c70" strokeDasharray="4 4" label={{ value: 'AVG', position: 'insideTopRight', fill: '#a57962', fontSize: 9 }} />{completedDuringSession.map(({ exercise, dayTitle }) => <ReferenceLine key={`${dayTitle}-${exercise.id}`} x={exercise.completedAtTimestamp!} stroke="#347b5c" strokeOpacity={0.5} strokeDasharray="2 3" />)}<Line type="monotone" dataKey="bpm" name="Heart rate" stroke="#347b5c" strokeWidth={2} dot={false} activeDot={{ r: 4, fill: '#347b5c', stroke: '#ffffff', strokeWidth: 2 }} connectNulls /></LineChart></ResponsiveContainer></div><div className="hr-chart-stats"><span><strong>{heartRateSamples.length}</strong> samples</span><span><strong>{selectedSession?.minBpm ?? Math.min(...heartRateSamples.map((sample) => sample.bpm))}</strong> bpm low</span><span><strong>{selectedSession?.avgBpm ?? '--'}</strong> bpm average</span><span><strong>{selectedSession?.maxBpm ?? Math.max(...heartRateSamples.map((sample) => sample.bpm))}</strong> bpm peak</span></div><SessionTiles stats={selectedStats} /></> : <div className="hr-chart-empty"><HeartPulse size={18} /><span>No heart-rate samples were stored for this session.</span></div>}{selectedSession && <><SessionAnalysisPanel analysis={sessionAnalyses[selectedSession.id]} running={sessionAnalysisRunning === selectedSession.id} busy={sessionAnalysisRunning !== ''} error={sessionAnalysisError?.id === selectedSession.id ? sessionAnalysisError.message : ''} onRun={() => void runSessionAnalysis(selectedSession.id)} /><SessionWorkouts windows={completedDuringSession} analysis={sessionAnalyses[selectedSession.id]} /></>}<div className="table-scroll"><table><thead><tr><th>DATE</th><th>SESSION</th><th>DURATION</th><th>AVG BPM</th><th>PEAK BPM</th><th>SAMPLES</th><th>DRIFT</th><th>EXERCISES</th></tr></thead><tbody>{sessions.map((session) => <tr key={session.id} className={selectedSession?.id === session.id ? 'selected-session-row' : ''} onClick={() => setSelectedSessionId(session.id)}><td><strong>{dateLabel(session.startTime)}</strong><span className="table-time">{timeLabel(session.startTime)}</span></td><td><span className="session-type"><Activity size={15} /> Workout</span></td><td>{durationLabel(session)}</td><td>{session.avgBpm ?? '--'} <span className="bpm-unit">bpm</span></td><td>{session.maxBpm ?? '--'} <span className="bpm-unit">bpm</span></td><td>{session.sampleCount}</td><td>{driftLabel(sessionStatsById.get(session.id)?.driftBpm ?? null)}</td><td>{sessionStatsById.get(session.id)?.windows.length || '--'}</td></tr>)}</tbody></table></div></> : <EmptyState loading={loading} error={error} title="No sessions recorded" onRetry={() => void loadData(authToken)} />}</section>}

          {view === 'Muscle groups' && <MuscleGroupsView plan={plan} loading={loading} error={error} onRetry={() => void loadData(authToken)} />}

          {view === 'Insights' && <InsightsView result={analytics} running={analyticsRunning} error={analyticsError} onRun={(question) => void runAnalytics(question)} />}

          {view === 'Equipment' && <section className="panel equipment-panel"><div className="panel-header"><div><div className="panel-kicker">EQUIPMENT</div><h2>Available equipment</h2></div><span className="equipment-count">{serviceState?.equipmentConfig ? Object.values(serviceState.equipmentConfig).filter(Boolean).length : 0} / 3</span></div>{serviceState?.equipmentConfig ? <div className="equipment-list"><EquipmentRow name="Resistance bands" enabled={serviceState.equipmentConfig.hasResistanceBands} icon={<Activity size={18} />} /><EquipmentRow name="Base bar" enabled={serviceState.equipmentConfig.hasBaseBar} icon={<Dumbbell size={18} />} /><EquipmentRow name="Base blocks" enabled={serviceState.equipmentConfig.hasBaseBlocks} icon={<Settings2 size={18} />} /></div> : <EmptyState loading={loading} error={error} title="Equipment not configured" onRetry={() => void loadData(authToken)} />}</section>}
        </div>
      </main>
    </div>
  )
}

function StatCard({ label, value, note, icon, suffix }: { label: string; value: string; note?: string; icon: React.ReactNode; suffix?: string }) {
  return <div className="stat-card"><div className="stat-top"><span>{label}</span><span className="stat-icon">{icon}</span></div><div className="stat-value">{value}{suffix && <small>{suffix}</small>}</div>{note && <div className="stat-note">{note}</div>}</div>
}

function EmptyInline({ icon, title }: { icon: React.ReactNode; title: string }) {
  return <div className="empty-inline"><span className="empty-icon">{icon}</span><strong>{title}</strong></div>
}

function EmptyState({ loading, error, title, onRetry }: { loading: boolean; error: string; title: string; onRetry: () => void }) {
  return <div className="empty-state"><span className="empty-icon large">{loading ? <LoaderCircle size={22} className="spin" /> : error ? <WifiOff size={21} /> : <Dumbbell size={21} />}</span><h3>{loading ? 'Loading your data' : error ? 'Service unavailable' : title}</h3>{error && <button className="outline-button" onClick={onRetry}><RefreshCw size={14} /> Retry</button>}</div>
}

function EquipmentRow({ name, enabled, icon }: { name: string; enabled: boolean; icon: React.ReactNode }) {
  return <div className="equipment-row"><span className="equipment-icon">{icon}</span><div className="equipment-copy"><strong>{name}</strong></div><span className={`equipment-state ${enabled ? 'ready' : ''}`}>{enabled ? <><Check size={13} /> Available</> : <><ArrowDownRight size={13} /> Not set</>}</span></div>
}

function driftLabel(driftBpm: number | null) {
  if (driftBpm == null) return '--'
  return `${driftBpm > 0 ? '+' : driftBpm < 0 ? '\u2212' : ''}${Math.abs(driftBpm)} bpm`
}

function SessionTiles({ stats }: { stats: SessionStats<Exercise> | null }) {
  if (!stats) return null
  const minutes = stats.durationMin != null ? Math.round(stats.durationMin) : null
  const tiles = [
    { label: 'DURATION', value: minutes != null ? `${Math.floor(minutes / 60)}h ${minutes % 60}m` : '--', note: '' },
    { label: 'PEAK REACHED', value: stats.peakAtMin != null ? `${stats.peakAtMin.toFixed(1)} min` : '--', note: stats.peakBpm != null ? `${stats.peakBpm} bpm into the session` : 'No heart-rate samples' },
    { label: 'HEART-RATE DRIFT', value: driftLabel(stats.driftBpm), note: 'Last third vs first third' },
    { label: 'MIN PER EXERCISE', value: stats.paceMinPerExercise != null ? stats.paceMinPerExercise.toFixed(1) : '--', note: '' },
  ]
  return (
    <div className="sa-tiles" aria-label="Session analytics">
      {tiles.map((tile) => <div className="sa-tile" key={tile.label}><span>{tile.label}</span><strong>{tile.value}</strong>{tile.note && <em>{tile.note}</em>}</div>)}
    </div>
  )
}

function SessionAnalysisPanel({ analysis, running, busy, error, onRun }: { analysis?: SessionAnalysis; running: boolean; busy: boolean; error: string; onRun: () => void }) {
  return (
    <div className="sx-panel">
      <div className="sx-head">
        <div className="panel-kicker">SESSION ANALYSIS</div>
        <button className="sx-run" onClick={onRun} disabled={busy}>
          {running ? <><LoaderCircle size={14} className="spin" /> Analysing</> : <><Sparkles size={14} /> {analysis ? 'Run again' : 'Analyse session'}</>}
        </button>
      </div>
      {error && <p className="sx-error" role="alert">{error}</p>}
      {analysis ? (
        <>
          <p className="sx-summary">{analysis.summary}</p>
          <p className="sx-meta">Generated {new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }).format(new Date(analysis.generatedAt))} · {analysis.model} · AI-generated, not medical advice</p>
        </>
      ) : !running && <p className="sx-hint">Sends this session's heart-rate and workout data to OpenAI.</p>}
    </div>
  )
}

function SessionWorkouts({ windows, analysis }: { windows: ExerciseWindow<Exercise>[]; analysis?: SessionAnalysis }) {
  const withHeartRate = windows.filter((item) => item.avgBpm != null)
  const hardest = withHeartRate.length > 1 ? withHeartRate.reduce((top, item) => (item.avgBpm! > top.avgBpm! ? item : top)) : null
  // Position and name must both match, in case the plan changed after the analysis was generated.
  const noteFor = (index: number, name: string) => analysis?.workouts.find((entry) => entry.position === index + 1 && entry.name === name)?.analysis
  return (
    <div className="sw-section">
      <div className="sw-head"><div className="panel-kicker">WORKOUTS COMPLETED</div><span className="sw-count">{windows.length}</span></div>
      {windows.length ? (
        <>
          <ol className="sw-list">
            {windows.map((item, index) => (
              <li className="sw-item" key={`${item.dayTitle}-${item.exercise.id}`}>
                <span className="sw-index">{index + 1}</span>
                <div className="sw-copy"><strong>{item.exercise.name}{item === hardest && <span className="sw-flag">Highest HR</span>}</strong><span>{item.dayTitle.split(':')[0]} · {item.exercise.sets} × {item.exercise.reps} · {item.exercise.equipment}</span></div>
                <div className="sw-hr">{item.avgBpm != null ? <><strong>{item.avgBpm} <small>avg bpm</small></strong><span>peak {item.peakBpm}</span></> : <span>No HR data</span>}</div>
                <div className="sw-time"><strong>{timeLabel(item.exercise.completedAtTimestamp!)}</strong><span>+{Math.round(item.minutesIntoSession)} min</span></div>
                {noteFor(index, item.exercise.name) && <p className="sw-analysis">{noteFor(index, item.exercise.name)}</p>}
              </li>
            ))}
          </ol>
          {withHeartRate.length > 0 && <p className="sw-note">Heart rate is estimated for the time between one completion and the previous one, so it is approximate.</p>}
        </>
      ) : (
        <p className="sw-empty">No exercises were marked complete during this session.</p>
      )}
    </div>
  )
}

export default App
