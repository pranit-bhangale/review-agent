export type DataSourceType = 'JSON' | 'PDF'
export type StageType = 'PLAN' | 'HITL' | 'EXECUTE' | 'VERDICT'
export type StreamState = 'START' | 'RUNNING' | 'STOP' | 'CANCELED'
export type EventType =
  | 'STAGE_STARTED'
  | 'TOKEN'
  | 'TOKEN_USAGE'
  | 'TOOL_CALL'
  | 'HITL_REQUIRED'
  | 'STAGE_COMPLETED'
  | 'VERDICT'
  | 'ERROR'
  | 'DONE'

export const API_VERSION = 'v1'

function apiHeaders(extra?: Record<string, string>): Record<string, string> {
  return {
    'X-API-Version': API_VERSION,
    ...extra,
  }
}

export interface ReviewSession {
  id: string
  title: string
  dataSourceId?: string | null
  promptTokens: number
  completionTokens: number
  totalTokens: number
  createdAt: string
  updatedAt: string
}

export interface TokenUsage {
  promptTokens: number
  completionTokens: number
  totalTokens: number
}

export interface DataSourceDescriptor {
  id: { value: string }
  name: string
  type: DataSourceType
  summary: string
  metadata: Record<string, unknown>
  attachedAt: string
}

export interface PlanStep {
  order: number
  title: string
  action: string
  targetHint: string
  expectedEvidence: string
}

export interface ReviewPlan {
  objective: string
  steps: PlanStep[]
  estimatedScope: string
  rationale: string
}

export interface ToolCallEvent {
  id: string
  name: string
  phase: 'STARTED' | 'COMPLETED'
  payloadChars: number
  responsePreview?: string | null
}

export interface ScoreCard {
  overallScore: number
  passed: boolean
  threshold: number
  confidence: number
  dimensionScores: Record<string, number>
  summary: string
}

export interface Verdict {
  decision: string
  answer: string
  scoreCard: ScoreCard
  keyFindings: string[]
  citations: string[]
  recommendations: string[]
}

export interface ReviewStreamEvent {
  runId: { value: string }
  type: EventType
  stage: StageType | null
  message: string
  data: unknown
  timestamp: string
}

export async function listSessions(): Promise<ReviewSession[]> {
  const res = await fetch('/api/sessions', { headers: apiHeaders() })
  if (!res.ok) throw new Error(await extractError(res))
  return res.json()
}

export async function createSession(title?: string, dataSourceId?: string): Promise<ReviewSession> {
  const res = await fetch('/api/sessions', {
    method: 'POST',
    headers: apiHeaders({ 'Content-Type': 'application/json' }),
    body: JSON.stringify({
      title: title?.trim() || undefined,
      dataSourceId: dataSourceId?.trim() || undefined,
    }),
  })
  if (!res.ok) throw new Error(await extractError(res))
  return res.json()
}

export async function deleteSession(sessionId: string): Promise<void> {
  const res = await fetch(`/api/sessions/${encodeURIComponent(sessionId)}`, {
    method: 'DELETE',
    headers: apiHeaders(),
  })
  if (!res.ok) throw new Error(await extractError(res))
}

export async function listDataSources(): Promise<DataSourceDescriptor[]> {
  const res = await fetch('/api/datasources', { headers: apiHeaders() })
  if (!res.ok) throw new Error(await extractError(res))
  return res.json()
}

export type UploadPhase = 'UPLOADING' | 'INDEXING' | 'INDEXED' | 'UPLOADED' | 'FAILED'

export interface UploadLifecycleEvent {
  phase: UploadPhase
  dataSourceId?: string | null
  name: string
  progress: number
  indexedChunks: number
  totalChunks: number
  message: string
  descriptor?: DataSourceDescriptor | null
  timestamp: string
}

export async function uploadDocumentStream(
  file: File,
  onEvent: (event: UploadLifecycleEvent) => void,
  name?: string,
): Promise<DataSourceDescriptor | null> {
  const form = new FormData()
  form.append('file', file)
  if (name?.trim()) form.append('name', name.trim())
  const res = await fetch('/api/datasources/upload/stream', {
    method: 'POST',
    headers: apiHeaders({ Accept: 'text/event-stream' }),
    body: form,
  })
  if (!res.ok || !res.body) throw new Error(await extractError(res))

  const reader = res.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let finalDescriptor: DataSourceDescriptor | null = null

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const frames = buffer.split('\n\n')
    buffer = frames.pop() ?? ''

    for (const frame of frames) {
      if (!frame.trim() || frame.startsWith(':')) continue
      let eventName = 'message'
      let dataLine = ''
      for (const line of frame.split('\n')) {
        if (line.startsWith('event:')) eventName = line.slice(6).trim()
        else if (line.startsWith('data:')) dataLine += line.slice(5).trim()
      }
      if (eventName === 'done') return finalDescriptor
      if (eventName === 'stream-error') throw new Error(dataLine || 'Upload stream failed')
      if (dataLine) {
        try {
          const parsed = JSON.parse(dataLine) as UploadLifecycleEvent
          onEvent(parsed)
          if (parsed.descriptor) finalDescriptor = parsed.descriptor
          if (parsed.phase === 'FAILED') throw new Error(parsed.message)
        } catch (err) {
          if (err instanceof Error && err.message && !err.message.includes('JSON')) throw err
        }
      }
    }
  }
  return finalDescriptor
}

export async function uploadDocument(file: File, name?: string): Promise<DataSourceDescriptor> {
  const form = new FormData()
  form.append('file', file)
  if (name?.trim()) form.append('name', name.trim())
  const res = await fetch('/api/datasources/upload', {
    method: 'POST',
    headers: apiHeaders(),
    body: form,
  })
  if (!res.ok) throw new Error(await extractError(res))
  return res.json()
}

export async function deleteDataSource(id: string): Promise<void> {
  const res = await fetch(`/api/datasources/${encodeURIComponent(id)}`, {
    method: 'DELETE',
    headers: apiHeaders(),
  })
  if (!res.ok) throw new Error(await extractError(res))
}

export async function stopStream(streamId: string): Promise<void> {
  await fetch(`/api/reviews/${encodeURIComponent(streamId)}/stop`, {
    method: 'POST',
    headers: apiHeaders(),
  })
}

export async function cancelStream(streamId: string): Promise<void> {
  await fetch(`/api/reviews/${encodeURIComponent(streamId)}/cancel`, {
    method: 'POST',
    headers: apiHeaders(),
  })
}

export async function consumeSse(
  url: string,
  body: unknown,
  onEvent: (event: ReviewStreamEvent) => void,
  onDone: () => void,
  signal?: AbortSignal,
): Promise<void> {
  const res = await fetch(url, {
    method: 'POST',
    headers: apiHeaders({ 'Content-Type': 'application/json', Accept: 'text/event-stream' }),
    body: JSON.stringify(body),
    signal,
  })
  if (!res.ok || !res.body) {
    throw new Error(await extractError(res))
  }
  const reader = res.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const frames = buffer.split('\n\n')
    buffer = frames.pop() ?? ''

    for (const frame of frames) {
      if (!frame.trim() || frame.startsWith(':')) continue
      let eventName = 'message'
      let dataLine = ''
      for (const line of frame.split('\n')) {
        if (line.startsWith('event:')) eventName = line.slice(6).trim()
        else if (line.startsWith('data:')) dataLine += line.slice(5).trim()
      }
      if (eventName === 'done') {
        onDone()
        return
      }
      if (eventName === 'stream-error') {
        throw new Error(dataLine || 'Stream failed')
      }
      if (dataLine) {
        try {
          onEvent(JSON.parse(dataLine) as ReviewStreamEvent)
        } catch {
          // ignore non-JSON heartbeat/control payloads
        }
      }
    }
  }
  onDone()
}

async function extractError(res: Response): Promise<string> {
  try {
    const json = (await res.json()) as { detail?: string; message?: string; title?: string }
    return json.detail || json.message || json.title || `HTTP ${res.status}`
  } catch {
    return `HTTP ${res.status}`
  }
}
