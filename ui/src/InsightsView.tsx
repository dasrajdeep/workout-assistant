import { useState } from 'react'
import type { FormEvent } from 'react'
import { ArrowUpRight, CircleHelp, LoaderCircle, Sparkles } from 'lucide-react'

export type AnalyticsInsight = { title: string; detail: string; category: string }

export type AnalyticsResult = {
  summary: string
  insights: AnalyticsInsight[]
  recommendations: string[]
  dataGaps: string[]
  model: string
  generatedAt: number
}

type Props = {
  result: AnalyticsResult | null
  running: boolean
  error: string
  onRun: (question: string) => void
}

const CATEGORIES: Record<string, { label: string; color: string }> = {
  consistency: { label: 'Consistency', color: '#555555' },
  heart_rate: { label: 'Heart rate', color: '#555555' },
  muscle_balance: { label: 'Muscle balance', color: '#555555' },
  progression: { label: 'Progression', color: '#555555' },
  recovery: { label: 'Recovery', color: '#555555' },
  equipment: { label: 'Equipment', color: '#555555' },
}

const SUGGESTIONS = [
  'Which muscle groups am I neglecting?',
  'How did my heart rate behave in my latest session?',
  'How consistent have I been recently?',
]

function generatedLabel(timestamp: number) {
  return new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' }).format(new Date(timestamp))
}

export default function InsightsView({ result, running, error, onRun }: Props) {
  const [question, setQuestion] = useState('')

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!running) onRun(question)
  }

  return (
    <>
      <section className="panel in-ask">
        <div className="panel-kicker">ANALYST</div>
        <h2>Ask about your training</h2>
        <form className="in-form" onSubmit={submit}>
          <input
            className="in-input"
            value={question}
            maxLength={500}
            onChange={(event) => setQuestion(event.target.value)}
            placeholder="e.g. Am I training my legs enough?"
            aria-label="Question for the analyst"
          />
          <button className="in-run" type="submit" disabled={running}>
            {running ? <><LoaderCircle size={15} className="spin" /> Analysing</> : <><Sparkles size={15} /> {result ? 'Run again' : 'Run analysis'}</>}
          </button>
        </form>
        <div className="in-suggestions">
          {SUGGESTIONS.map((suggestion) => (
            <button key={suggestion} type="button" className="in-chip" onClick={() => setQuestion(suggestion)} disabled={running}>{suggestion}</button>
          ))}
        </div>
        <p className="in-privacy">Running an analysis sends your workout plan and training data to OpenAI.</p>
      </section>

      {error && <div className="error-banner in-error" role="alert"><span>{error}</span></div>}

      {!result && !running && !error && (
        <section className="panel in-empty">
          <span className="empty-icon large"><Sparkles size={21} /></span>
          <h3>No analysis yet</h3>
        </section>
      )}

      {running && !result && (
        <section className="panel in-empty" aria-live="polite">
          <span className="empty-icon large"><LoaderCircle size={22} className="spin" /></span>
          <h3>Analysing your training</h3>
        </section>
      )}

      {result && (
        <div className={`in-results ${running ? 'busy' : ''}`}>
          <section className="panel in-summary">
            <div className="panel-kicker">SUMMARY</div>
            <p>{result.summary}</p>
          </section>

          {result.insights.length > 0 && (
            <div className="in-grid">
              {result.insights.map((insight) => {
                const category = CATEGORIES[insight.category] ?? { label: insight.category, color: '#555555' }
                return (
                  <article className="panel in-card" key={`${insight.category}-${insight.title}`} style={{ borderTopColor: category.color }}>
                    <span className="in-tag" style={{ color: category.color }}>{category.label.toUpperCase()}</span>
                    <h3>{insight.title}</h3>
                    <p>{insight.detail}</p>
                  </article>
                )
              })}
            </div>
          )}

          {result.recommendations.length > 0 && (
            <section className="panel in-recs">
              <div className="panel-kicker">RECOMMENDATIONS</div>
              <ol>
                {result.recommendations.map((recommendation, index) => (
                  <li key={recommendation}><span className="in-rec-index">{index + 1}</span><span>{recommendation}</span></li>
                ))}
              </ol>
            </section>
          )}

          {result.dataGaps.length > 0 && (
            <section className="in-gaps">
              <CircleHelp size={15} />
              <div><strong>Limits of this analysis</strong><ul>{result.dataGaps.map((gap) => <li key={gap}>{gap}</li>)}</ul></div>
            </section>
          )}

          <footer className="in-meta"><ArrowUpRight size={12} /> Generated {generatedLabel(result.generatedAt)} · {result.model} · AI-generated, not medical advice</footer>
        </div>
      )}
    </>
  )
}
