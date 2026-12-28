import {
  AlertTriangle,
  CheckCircle2,
  ChevronLeft,
  FileJson,
  FileText,
  Home,
  Loader2,
  MessageSquare,
  Play,
  Plus,
  ShieldAlert,
  Square,
  Trash2,
  Upload,
  Wrench,
  XCircle,
} from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import {
  cancelStream,
  consumeSse,
  createSession,
  deleteDataSource,
  deleteSession,
  listDataSources,
  listSessions,
  stopStream,
  uploadDocumentStream,
  type DataSourceDescriptor,
  type ReviewPlan,
  type ReviewSession,
  type ReviewStreamEvent,
  type StageType,
  type StreamState,
  type TokenUsage,
  type ToolCallEvent,
  type UploadLifecycleEvent,
  type Verdict,
} from '../lib/api'
import { cn } from '../lib/utils'
import { ThemeToggle } from './ThemeToggle'
import { Badge } from './ui/badge'
import { Button } from './ui/button'
import { Card, CardContent, CardHeader, CardTitle } from './ui/card'
import { Input } from './ui/input'

const STAGES: StageType[] = ['PLAN', 'HITL', 'EXECUTE', 'VERDICT']

function stateVariant(state: StreamState) {
  switch (state) {
    case 'RUNNING':
      return 'info' as const
    case 'STOP':
      return 'success' as const
    case 'CANCELED':
      return 'destructive' as const
    default:
      return 'secondary' as const
  }
}

export function Playground({ onBackHome }: { onBackHome: () => void }) {
  const [sidebarOpen, setSidebarOpen] = useState(true)
  const [sessions, setSessions] = useState<ReviewSession[]>([])
  const [selectedSessionId, setSelectedSessionId] = useState<string>('')
  const [sources, setSources] = useState<DataSourceDescriptor[]>([])
  const [selectedSourceId, setSelectedSourceId] = useState<string>('')
  const [uploading, setUploading] = useState(false)
  const [uploadEvent, setUploadEvent] = useState<UploadLifecycleEvent | null>(null)
  const [question, setQuestion] = useState('')
  const [focusArea, setFocusArea] = useState('')
  const [feedback, setFeedback] = useState('')
  const [streamState, setStreamState] = useState<StreamState>('START')
  const [activeStage, setActiveStage] = useState<StageType | null>(null)
  const [completedStages, setCompletedStages] = useState<Set<StageType>>(new Set())
  const [runId, setRunId] = useState<string | null>(null)
  const [plan, setPlan] = useState<ReviewPlan | null>(null)
  const [awaitingHitl, setAwaitingHitl] = useState(false)
  const [toolCalls, setToolCalls] = useState<ToolCallEvent[]>([])
  const [toolsExpanded, setToolsExpanded] = useState(true)
  const toolsCollapseTimerRef = useRef<number | null>(null)
  const [tokenUsage, setTokenUsage] = useState<TokenUsage>({
    promptTokens: 0,
    completionTokens: 0,
    totalTokens: 0,
  })
  const [verdict, setVerdict] = useState<Verdict | null>(null)
  const [error, setError] = useState<string | null>(null)
  const abortRef = useRef<AbortController | null>(null)
  const fileInputRef = useRef<HTMLInputElement | null>(null)

  useEffect(() => {
    listSessions()
      .then((list) => {
        setSessions(list)
        if (list.length > 0) setSelectedSessionId(list[0].id)
      })
      .catch(() => {
        // Backend may not be running yet; keep UI ready.
      })
    listDataSources()
      .then((list) => {
        setSources(list)
        if (list.length > 0) setSelectedSourceId(list[0].id.value)
      })
      .catch(() => {
        // Backend may not be running yet; keep UI ready.
      })
  }, [])

  const handleCreateSession = async () => {
    setError(null)
    try {
      const created = await createSession(`Session ${sessions.length + 1}`, selectedSourceId || undefined)
      setSessions((prev) => [created, ...prev])
      setSelectedSessionId(created.id)
      setTokenUsage({ promptTokens: 0, completionTokens: 0, totalTokens: 0 })
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to create session')
    }
  }

  const handleDeleteSession = async (id: string) => {
    try {
      await deleteSession(id)
      setSessions((prev) => prev.filter((s) => s.id !== id))
      if (selectedSessionId === id) setSelectedSessionId('')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to delete session')
    }
  }

  const handleFileUpload = async (file: File | undefined) => {
    if (!file) return
    setUploading(true)
    setError(null)
    setUploadEvent(null)
    try {
      const ds = await uploadDocumentStream(file, (evt) => setUploadEvent(evt))
      if (ds) {
        setSources((prev) => [ds, ...prev])
        setSelectedSourceId(ds.id.value)
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Upload failed')
    } finally {
      setUploading(false)
      if (fileInputRef.current) fileInputRef.current.value = ''
    }
  }

  const handleRemoveSource = async (id: string) => {
    try {
      await deleteDataSource(id)
      setSources((prev) => prev.filter((s) => s.id.value !== id))
      if (selectedSourceId === id) setSelectedSourceId('')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to remove datasource')
    }
  }

  const handleStreamEvent = (event: ReviewStreamEvent) => {
    if (event.runId?.value) setRunId(event.runId.value)
    if (event.stage) setActiveStage(event.stage)

    switch (event.type) {
      case 'STAGE_COMPLETED':
        if (event.stage) {
          setCompletedStages((prev) => new Set(prev).add(event.stage!))
        }
        if (event.stage === 'PLAN' && event.data) {
          setPlan(event.data as ReviewPlan)
        }
        break
      case 'HITL_REQUIRED':
        setAwaitingHitl(true)
        if (event.data) setPlan(event.data as ReviewPlan)
        break
      case 'TOOL_CALL':
        if (event.data) {
          const tc = event.data as ToolCallEvent
          setToolCalls((prev) => [...prev, tc])
          setToolsExpanded(true)
          if (toolsCollapseTimerRef.current) {
            window.clearTimeout(toolsCollapseTimerRef.current)
          }
          if (tc.phase === 'COMPLETED') {
            toolsCollapseTimerRef.current = window.setTimeout(() => {
              setToolsExpanded(false)
            }, 2000)
          }
        }
        break
      case 'TOKEN_USAGE':
        if (event.data) {
          const delta = event.data as TokenUsage
          setTokenUsage((prev) => ({
            promptTokens: prev.promptTokens + (delta.promptTokens || 0),
            completionTokens: prev.completionTokens + (delta.completionTokens || 0),
            totalTokens: prev.totalTokens + (delta.totalTokens || 0),
          }))
        }
        break
      case 'VERDICT':
        if (event.data) setVerdict(event.data as Verdict)
        break
      case 'ERROR':
        setError(event.message)
        setStreamState('CANCELED')
        break
      default:
        break
    }
  }

  const startReview = async () => {
    if (!selectedSessionId || !selectedSourceId || !question.trim()) return
    abortRef.current?.abort()
    const controller = new AbortController()
    abortRef.current = controller

    setError(null)
    setPlan(null)
    setVerdict(null)
    setToolCalls([])
    setTokenUsage({ promptTokens: 0, completionTokens: 0, totalTokens: 0 })
    setAwaitingHitl(false)
    setCompletedStages(new Set())
    setActiveStage('PLAN')
    setStreamState('RUNNING')

    try {
      await consumeSse(
        '/api/reviews',
        {
          sessionId: selectedSessionId,
          dataSourceId: selectedSourceId,
          question: question.trim(),
          focusArea: focusArea.trim() || undefined,
        },
        handleStreamEvent,
        () => setStreamState((prev) => (prev === 'CANCELED' ? prev : 'STOP')),
        controller.signal,
      )
    } catch (err) {
      if ((err as Error).name !== 'AbortError') {
        setError(err instanceof Error ? err.message : 'Review stream failed')
        setStreamState('CANCELED')
      }
    }
  }

  const submitHitl = async (action: 'APPROVE' | 'REJECT') => {
    if (!runId) return
    abortRef.current?.abort()
    const controller = new AbortController()
    abortRef.current = controller

    setError(null)
    setAwaitingHitl(false)
    setStreamState('RUNNING')

    try {
      await consumeSse(
        `/api/reviews/${encodeURIComponent(runId)}/resume`,
        { action, feedback: feedback.trim() || undefined },
        handleStreamEvent,
        () => setStreamState((prev) => (prev === 'CANCELED' ? prev : 'STOP')),
        controller.signal,
      )
      setFeedback('')
    } catch (err) {
      if ((err as Error).name !== 'AbortError') {
        setError(err instanceof Error ? err.message : 'HITL action failed')
        setStreamState('CANCELED')
      }
    }
  }

  const handleStop = async () => {
    abortRef.current?.abort()
    if (runId) await stopStream(runId).catch(() => {})
    setStreamState('STOP')
  }

  const handleCancel = async () => {
    abortRef.current?.abort()
    if (runId) await cancelStream(runId).catch(() => {})
    setStreamState('CANCELED')
  }

  return (
    <div className="flex h-screen w-full overflow-hidden bg-background text-foreground antialiased font-sans">
      {/* Collapsible Left Sidebar */}
      <aside
        className={cn(
          'hidden md:flex flex-col border-r border-border/70 bg-card/95 backdrop-blur-md transition-all duration-200 z-30 select-none',
          sidebarOpen ? 'w-72' : 'w-16',
        )}
      >
        <div
          onClick={() => setSidebarOpen((o) => !o)}
          role="button"
          tabIndex={0}
          onKeyDown={(e) => e.key === 'Enter' && setSidebarOpen((o) => !o)}
          className="flex h-14 items-center justify-between border-b border-border/60 px-3 hover:bg-accent/40 transition-colors"
        >
          <div className="flex items-center gap-2.5 overflow-hidden">
            <div className="flex size-7 shrink-0 items-center justify-center rounded-[10px] border border-border/80 bg-secondary dark:bg-zinc-800 shadow-xs">
              <Wrench className="size-3.5 text-foreground" />
            </div>
            {sidebarOpen && <span className="truncate text-xs font-bold tracking-tight">Datasources</span>}
          </div>
          {sidebarOpen && <ChevronLeft className="size-3.5 text-muted-foreground" />}
        </div>

        {sidebarOpen && (
          <div className="flex-1 overflow-y-auto p-3 space-y-4">
            <div className="rounded-xl border border-dashed border-border bg-muted/20 p-4 text-center space-y-2">
              <Upload className="mx-auto size-5 text-muted-foreground" />
              <p className="text-[11px] text-muted-foreground">Upload `.json` or `.pdf` document</p>
              <input
                ref={fileInputRef}
                type="file"
                accept=".json,.pdf,application/json,application/pdf"
                className="hidden"
                onChange={(e) => handleFileUpload(e.target.files?.[0])}
              />
              <Button
                size="sm"
                variant="outline"
                disabled={uploading}
                onClick={() => fileInputRef.current?.click()}
                className="w-full"
              >
                {uploading ? <Loader2 className="size-3.5 animate-spin" /> : <Upload className="size-3.5" />}
                Upload JSON / PDF
              </Button>
              {uploadEvent && (
                <div className="space-y-1.5 rounded-lg border border-border bg-background/80 p-2 text-left">
                  <div className="flex items-center justify-between gap-1">
                    <Badge
                      variant={
                        uploadEvent.phase === 'FAILED'
                          ? 'destructive'
                          : uploadEvent.phase === 'UPLOADED' || uploadEvent.phase === 'INDEXED'
                            ? 'success'
                            : 'info'
                      }
                      className="text-[9px]"
                    >
                      {uploadEvent.phase}
                    </Badge>
                    <span className="font-mono text-[10px] text-muted-foreground">{uploadEvent.progress}%</span>
                  </div>
                  <div className="h-1 w-full rounded-full bg-muted">
                    <div
                      className="h-1 rounded-full bg-primary transition-all duration-200"
                      style={{ width: `${Math.min(100, Math.max(0, uploadEvent.progress))}%` }}
                    />
                  </div>
                  <p className="truncate text-[10px] text-muted-foreground">{uploadEvent.message}</p>
                </div>
              )}
            </div>

            {/* Sessions */}
            <div className="space-y-1.5">
              <div className="flex items-center justify-between px-1">
                <p className="text-[10px] font-semibold uppercase tracking-wider text-muted-foreground/80">
                  Sessions ({sessions.length})
                </p>
                <Button size="icon-xs" variant="ghost" onClick={handleCreateSession} aria-label="New session">
                  <Plus className="size-3.5" />
                </Button>
              </div>
              {sessions.length === 0 ? (
                <Button size="sm" variant="outline" onClick={handleCreateSession} className="w-full">
                  <Plus className="size-3.5" />
                  Create Session
                </Button>
              ) : (
                sessions.map((sess) => {
                  const active = selectedSessionId === sess.id
                  return (
                    <div
                      key={sess.id}
                      onClick={() => setSelectedSessionId(sess.id)}
                      role="button"
                      tabIndex={0}
                      onKeyDown={(e) => e.key === 'Enter' && setSelectedSessionId(sess.id)}
                      className={cn(
                        'flex items-center justify-between gap-2 rounded-xl border px-3 py-2 text-xs transition-all',
                        active
                          ? 'bg-primary/10 text-primary font-semibold border-primary/20 shadow-xs'
                          : 'border-transparent text-muted-foreground hover:bg-accent hover:text-foreground',
                      )}
                    >
                      <div className="flex items-center gap-2 overflow-hidden">
                        <MessageSquare className="size-3.5 shrink-0" />
                        <div className="min-w-0">
                          <p className="truncate">{sess.title}</p>
                          <p className="truncate font-mono text-[10px] text-muted-foreground">
                            {sess.totalTokens.toLocaleString()} tok
                          </p>
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation()
                          handleDeleteSession(sess.id)
                        }}
                        className="rounded-md p-1 text-muted-foreground hover:bg-destructive/10 hover:text-destructive"
                        aria-label="Delete session"
                      >
                        <Trash2 className="size-3" />
                      </button>
                    </div>
                  )
                })
              )}
            </div>

            <div className="h-px bg-border/60" />

            {/* Attached datasources */}
            <div className="space-y-1.5">
              <p className="px-1 text-[10px] font-semibold uppercase tracking-wider text-muted-foreground/80">
                Attached ({sources.length})
              </p>
              {sources.length === 0 ? (
                <p className="px-1 text-[11px] text-muted-foreground">No datasource attached yet.</p>
              ) : (
                sources.map((src) => {
                  const active = selectedSourceId === src.id.value
                  const Icon = src.type === 'PDF' ? FileText : FileJson
                  return (
                    <div
                      key={src.id.value}
                      onClick={() => setSelectedSourceId(src.id.value)}
                      role="button"
                      tabIndex={0}
                      onKeyDown={(e) => e.key === 'Enter' && setSelectedSourceId(src.id.value)}
                      className={cn(
                        'flex items-center justify-between gap-2 rounded-xl border px-3 py-2 text-xs transition-all',
                        active
                          ? 'bg-primary/10 text-primary font-semibold border-primary/20 shadow-xs'
                          : 'border-transparent text-muted-foreground hover:bg-accent hover:text-foreground',
                      )}
                    >
                      <div className="flex items-center gap-2 overflow-hidden">
                        <Icon className="size-3.5 shrink-0" />
                        <div className="min-w-0">
                          <p className="truncate">{src.name}</p>
                          <p className="truncate text-[10px] text-muted-foreground">{src.type}</p>
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={(e) => {
                          e.stopPropagation()
                          handleRemoveSource(src.id.value)
                        }}
                        className="rounded-md p-1 text-muted-foreground hover:bg-destructive/10 hover:text-destructive"
                        aria-label="Remove datasource"
                      >
                        <Trash2 className="size-3" />
                      </button>
                    </div>
                  )
                })
              )}
            </div>
          </div>
        )}
      </aside>

      {/* Main Column */}
      <div className="flex flex-1 flex-col overflow-hidden">
        {/* Top Bar */}
        <header className="flex h-14 shrink-0 items-center justify-between gap-2 border-b border-border/70 bg-card/80 px-3 sm:px-4 backdrop-blur-md z-40">
          <div className="flex items-center gap-2.5">
            <Button variant="ghost" size="icon-sm" onClick={onBackHome} aria-label="Home">
              <Home className="size-4" />
            </Button>
            <div className="flex size-6 items-center justify-center rounded-lg bg-primary text-primary-foreground text-[11px] font-bold">
              R
            </div>
            <span className="text-xs font-bold tracking-tight">Review Agent</span>
            <Badge variant={stateVariant(streamState)}>
              {streamState === 'RUNNING' && <span className="size-1.5 rounded-full bg-current animate-pulse" />}
              {streamState}
            </Badge>
          </div>
          <div className="flex items-center gap-2">
            {runId && <span className="hidden sm:inline font-mono text-[10px] text-muted-foreground">{runId}</span>}
            <div className="mx-1 h-4 w-px bg-border/80" />
            <ThemeToggle />
          </div>
        </header>

        {/* Scrollable Content */}
        <main className="flex-1 overflow-y-auto">
          <div className="mx-auto max-w-6xl space-y-6 p-4 sm:p-6 lg:p-8">
            {error && (
              <div className="flex items-center gap-2 rounded-lg border border-red-500/20 bg-red-500/10 p-3 text-xs text-red-600 dark:text-red-400">
                <ShieldAlert className="size-4 shrink-0" />
                <span>{error}</span>
              </div>
            )}

            {/* Prompt & Controls Card */}
            <Card>
              <CardContent className="space-y-3 p-4">
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-4">
                  <Input
                    className="sm:col-span-3"
                    placeholder="Ask a review question grounded in the attached datasource..."
                    value={question}
                    onChange={(e) => setQuestion(e.target.value)}
                    onKeyDown={(e) => e.key === 'Enter' && startReview()}
                  />
                  <Input
                    placeholder="Focus area (optional)"
                    value={focusArea}
                    onChange={(e) => setFocusArea(e.target.value)}
                  />
                </div>
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-1.5">
                    {STAGES.map((stage) => {
                      const done = completedStages.has(stage)
                      const current = activeStage === stage && streamState === 'RUNNING'
                      return (
                        <Badge
                          key={stage}
                          variant={done ? 'success' : current ? 'info' : 'outline'}
                          className="text-[9px]"
                        >
                          {stage}
                        </Badge>
                      )
                    })}
                  </div>
                  <div className="flex items-center gap-2">
                    <Button
                      size="sm"
                      disabled={!selectedSessionId || !selectedSourceId || !question.trim() || streamState === 'RUNNING'}
                      onClick={startReview}
                    >
                      {streamState === 'RUNNING' ? (
                        <Loader2 className="size-3.5 animate-spin" />
                      ) : (
                        <Play className="size-3.5" />
                      )}
                      Start
                    </Button>
                    <Button size="sm" variant="outline" disabled={streamState !== 'RUNNING'} onClick={handleStop}>
                      <Square className="size-3.5" />
                      Stop
                    </Button>
                    <Button
                      size="sm"
                      variant="destructive"
                      disabled={streamState !== 'RUNNING'}
                      onClick={handleCancel}
                    >
                      <XCircle className="size-3.5" />
                      Cancel
                    </Button>
                  </div>
                </div>
              </CardContent>
            </Card>

            {tokenUsage.totalTokens > 0 && (
              <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                <Card className="p-4">
                  <p className="text-[10px] font-semibold uppercase tracking-wider text-muted-foreground">
                    Total Tokens
                  </p>
                  <p className="mt-1 font-mono text-xl font-bold text-foreground">
                    {tokenUsage.totalTokens.toLocaleString()}
                  </p>
                </Card>
                <Card className="p-4">
                  <p className="text-[10px] font-semibold uppercase tracking-wider text-muted-foreground">
                    Prompt Tokens
                  </p>
                  <p className="mt-1 font-mono text-xl font-bold text-blue-600 dark:text-blue-400">
                    {tokenUsage.promptTokens.toLocaleString()}
                  </p>
                </Card>
                <Card className="p-4">
                  <p className="text-[10px] font-semibold uppercase tracking-wider text-muted-foreground">
                    Completion Tokens
                  </p>
                  <p className="mt-1 font-mono text-xl font-bold text-emerald-600 dark:text-emerald-400">
                    {tokenUsage.completionTokens.toLocaleString()}
                  </p>
                </Card>
              </div>
            )}

            {/* Plan / HITL Card */}
            {plan && (
              <Card>
                <CardHeader className="flex flex-row items-center justify-between">
                  <CardTitle>Review Plan</CardTitle>
                  {awaitingHitl && (
                    <Badge variant="warning">
                      <AlertTriangle className="size-3" />
                      HITL Approval Required
                    </Badge>
                  )}
                </CardHeader>
                <CardContent className="space-y-3">
                  <p className="text-xs text-foreground">{plan.objective}</p>
                  <div className="space-y-2">
                    {plan.steps.map((step) => (
                      <div
                        key={step.order}
                        className="rounded-lg border border-border bg-muted/20 p-2.5 text-xs"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="font-semibold">
                            {step.order}. {step.title}
                          </span>
                          <span className="font-mono text-[10px] text-muted-foreground">{step.targetHint}</span>
                        </div>
                        <p className="mt-1 text-[11px] text-muted-foreground">{step.action}</p>
                      </div>
                    ))}
                  </div>
                  {awaitingHitl && (
                    <div className="flex flex-col gap-2 border-t border-border pt-3 sm:flex-row">
                      <Input
                        placeholder="Optional reviewer feedback..."
                        value={feedback}
                        onChange={(e) => setFeedback(e.target.value)}
                      />
                      <div className="flex gap-2">
                        <Button size="sm" onClick={() => submitHitl('APPROVE')}>
                          <CheckCircle2 className="size-3.5" />
                          Approve
                        </Button>
                        <Button size="sm" variant="destructive" onClick={() => submitHitl('REJECT')}>
                          <XCircle className="size-3.5" />
                          Reject
                        </Button>
                      </div>
                    </div>
                  )}
                </CardContent>
              </Card>
            )}

            {/* Tool Call Observer (auto-minimizes 2s after completion) */}
            {toolCalls.length > 0 && (
              <Card>
                <CardHeader
                  onClick={() => setToolsExpanded((open) => !open)}
                  role="button"
                  tabIndex={0}
                  onKeyDown={(e) => e.key === 'Enter' && setToolsExpanded((open) => !open)}
                  className="flex flex-row items-center justify-between cursor-pointer hover:bg-muted/20 transition-colors"
                >
                  <div className="flex items-center gap-2">
                    <CardTitle>Tool Call Observer</CardTitle>
                    <Badge variant="secondary" className="text-[9px]">
                      {toolCalls.length}
                    </Badge>
                  </div>
                  <span className="text-[10px] font-medium text-muted-foreground">
                    {toolsExpanded ? 'Minimize' : 'Expand'}
                  </span>
                </CardHeader>
                {toolsExpanded && (
                  <CardContent className="divide-y divide-border p-0">
                    {toolCalls.map((tc, idx) => (
                      <div key={`${tc.id}-${idx}`} className="flex items-center justify-between gap-3 px-4 py-2.5 text-xs">
                        <div className="flex items-center gap-2 min-w-0">
                          <Wrench className="size-3.5 shrink-0 text-muted-foreground" />
                          <span className="truncate font-medium">{tc.name}</span>
                        </div>
                        <div className="flex items-center gap-2">
                          {tc.payloadChars > 0 && (
                            <span className="font-mono text-[10px] text-muted-foreground">{tc.payloadChars} chars</span>
                          )}
                          <Badge variant={tc.phase === 'COMPLETED' ? 'success' : 'info'} className="text-[9px]">
                            {tc.phase}
                          </Badge>
                        </div>
                      </div>
                    ))}
                  </CardContent>
                )}
              </Card>
            )}

            {/* Verdict & ScoreCard */}
            {verdict && (
              <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
                <Card className="p-5 space-y-3">
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-medium text-muted-foreground">Overall Score</span>
                    <Badge variant={verdict.scoreCard.passed ? 'success' : 'warning'}>
                      {verdict.decision}
                    </Badge>
                  </div>
                  <div className="text-2xl font-bold text-foreground">
                    {verdict.scoreCard.overallScore}
                    <span className="text-xs font-normal text-muted-foreground"> / 100</span>
                  </div>
                  <div className="space-y-2 pt-1">
                    {Object.entries(verdict.scoreCard.dimensionScores).map(([key, val]) => (
                      <div key={key} className="space-y-1">
                        <div className="flex justify-between text-[11px]">
                          <span className="capitalize text-muted-foreground">{key}</span>
                          <span className="font-mono">{val}</span>
                        </div>
                        <div className="h-1.5 w-full rounded-full bg-muted">
                          <div
                            className="h-1.5 rounded-full bg-primary transition-all"
                            style={{ width: `${Math.min(100, Math.max(0, val))}%` }}
                          />
                        </div>
                      </div>
                    ))}
                  </div>
                </Card>

                <Card className="lg:col-span-2">
                  <CardHeader>
                    <CardTitle>Verdict</CardTitle>
                  </CardHeader>
                  <CardContent className="space-y-3 text-xs">
                    <p className="leading-relaxed text-foreground">{verdict.answer}</p>
                    {verdict.citations.length > 0 && (
                      <div className="flex flex-wrap gap-1.5">
                        {verdict.citations.map((c) => (
                          <Badge key={c} variant="secondary" className="font-mono text-[10px]">
                            {c}
                          </Badge>
                        ))}
                      </div>
                    )}
                    {verdict.recommendations.length > 0 && (
                      <div className="space-y-1 border-t border-border pt-3">
                        <p className="text-[10px] font-semibold uppercase tracking-wider text-muted-foreground">
                          Recommendations
                        </p>
                        <ul className="list-disc space-y-1 pl-4 text-[11px] text-muted-foreground">
                          {verdict.recommendations.map((r) => (
                            <li key={r}>{r}</li>
                          ))}
                        </ul>
                      </div>
                    )}
                  </CardContent>
                </Card>
              </div>
            )}
          </div>
        </main>
      </div>
    </div>
  )
}
