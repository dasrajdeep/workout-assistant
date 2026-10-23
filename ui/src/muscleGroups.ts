export type MuscleGroup =
  | 'Chest'
  | 'Shoulders'
  | 'Triceps'
  | 'Back'
  | 'Biceps'
  | 'Core'
  | 'Quads'
  | 'Glutes'
  | 'Hamstrings'
  | 'Calves'

export type Region = 'Upper body' | 'Core' | 'Lower body'

export const REGIONS: Region[] = ['Upper body', 'Core', 'Lower body']

export const MUSCLE_GROUPS: { name: MuscleGroup; region: Region; color: string }[] = [
  { name: 'Chest', region: 'Upper body', color: '#c9705c' },
  { name: 'Shoulders', region: 'Upper body', color: '#c99a52' },
  { name: 'Triceps', region: 'Upper body', color: '#b7835f' },
  { name: 'Back', region: 'Upper body', color: '#4f86a0' },
  { name: 'Biceps', region: 'Upper body', color: '#7a8fb8' },
  { name: 'Core', region: 'Core', color: '#3f8a68' },
  { name: 'Quads', region: 'Lower body', color: '#6a9a54' },
  { name: 'Glutes', region: 'Lower body', color: '#a5707f' },
  { name: 'Hamstrings', region: 'Lower body', color: '#8a7ab0' },
  { name: 'Calves', region: 'Lower body', color: '#5f9a96' },
]

export type PlanExercise = {
  id: string
  name: string
  sets: string
  reps: string
  equipment: string
  isCompleted?: boolean
}

export type PlanLike = {
  days: { id: string; dayTitle: string; exercises: PlanExercise[] }[]
}

export type Placement = {
  exercise: PlanExercise
  dayTitle: string
  role: 'primary' | 'secondary'
}

export type GroupSummary = {
  name: MuscleGroup
  region: Region
  color: string
  placements: Placement[]
  directSets: number
}

type Rule = { match: RegExp; primary: MuscleGroup[]; secondary: MuscleGroup[] }

// Order matters: the first matching rule wins, so specific movements precede generic ones.
const RULES: Rule[] = [
  { match: /pike push|handstand|overhead press|shoulder press|lateral raise|front raise|arnold/i, primary: ['Shoulders'], secondary: ['Triceps', 'Chest'] },
  { match: /\bdips?\b/i, primary: ['Triceps', 'Chest'], secondary: ['Shoulders'] },
  { match: /push[- ]?ups?|bench press|chest press/i, primary: ['Chest'], secondary: ['Shoulders', 'Triceps', 'Core'] },
  { match: /tricep|skull ?crusher|close[- ]grip/i, primary: ['Triceps'], secondary: ['Shoulders'] },
  { match: /pull[- ]?ups?|chin[- ]?ups?|\brows?\b|pull[- ]?down|face pull/i, primary: ['Back'], secondary: ['Biceps'] },
  { match: /curl/i, primary: ['Biceps'], secondary: [] },
  { match: /superman|back extension|reverse fly/i, primary: ['Back', 'Glutes'], secondary: [] },
  { match: /glute bridge|hip thrust|donkey kick|fire hydrant/i, primary: ['Glutes'], secondary: ['Hamstrings'] },
  { match: /deadlift|hamstring|nordic|good morning/i, primary: ['Hamstrings'], secondary: ['Glutes', 'Back'] },
  { match: /calf/i, primary: ['Calves'], secondary: [] },
  { match: /squat|lunge|step[- ]?up|wall sit|pistol/i, primary: ['Quads'], secondary: ['Glutes', 'Hamstrings'] },
  { match: /l[- ]?sit/i, primary: ['Core'], secondary: ['Triceps', 'Shoulders'] },
  { match: /plank|hollow|tuck hold|crunch|sit[- ]?ups?|leg raise|knee raise|mountain climber|dead bug|bird dog|russian twist|v[- ]?ups?|flutter/i, primary: ['Core'], secondary: [] },
]

export function setCount(sets: string): number {
  const parsed = parseInt(sets, 10)
  return Number.isFinite(parsed) ? parsed : 0
}

export function categorizeWorkouts(plan: PlanLike | null | undefined) {
  const groups: GroupSummary[] = MUSCLE_GROUPS.map((group) => ({ ...group, placements: [], directSets: 0 }))
  const byName = new Map(groups.map((group) => [group.name, group]))
  const uncategorized: Placement[] = []

  for (const day of plan?.days ?? []) {
    for (const exercise of day.exercises) {
      const rule = RULES.find((candidate) => candidate.match.test(exercise.name))
      const base = { exercise, dayTitle: day.dayTitle }
      if (!rule) {
        uncategorized.push({ ...base, role: 'primary' })
        continue
      }
      for (const name of rule.primary) {
        const group = byName.get(name)!
        group.placements.push({ ...base, role: 'primary' })
        group.directSets += setCount(exercise.sets)
      }
      for (const name of rule.secondary) {
        byName.get(name)!.placements.push({ ...base, role: 'secondary' })
      }
    }
  }

  return { groups, uncategorized }
}
