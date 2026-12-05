import { useCallback, useEffect, useRef, useState } from 'react'
import {
  AlertTriangle,
  Bot,
  CheckCircle2,
  ExternalLink,
  Film,
  Globe,
  ImagePlus,
  Languages,
  Loader2,
  MessageSquare,
  PawPrint,
  Plus,
  RefreshCw,
  Send,
  Sparkles,
  Trash2,
  User,
  Utensils,
  X,
} from 'lucide-react'
import { Badge, Button, Card, Dialog, Skeleton, useToast } from '@/components/ui'
import { AppShell } from '@/layouts/AppShell'
import { getApiErrorMessage } from '@/services/apiClient'
import {
  chatService,
  type ChatConversation,
  type ChatMessage,
  type SearchResultItem,
} from '@/services/chatService'
import { usePets } from '@/store/PetContext'
import type { SystemHealthStatus } from '@/types/api'
import { resizeImageToBase64, resolveAssetUrl } from '@/utils/media'
import { extractVideoStoryboard, type ExtractedVideoStoryboard } from '@/utils/videoFrames'

type ChatMode = 'chat' | 'nutrition' | 'search'

interface PendingAttachment {
  kind: 'image' | 'video'
  base64: string
  previewDataUrl: string
  fileName: string
  storyboard?: ExtractedVideoStoryboard
}

interface StreamingState {
  status: string
  partialText: string
}

const SUGGESTED_PROMPTS = [
  'Why is my pet scratching or licking paws more than usual?',
  'Check if boiled sweet potato and pumpkin are safe daily treats.',
  'Suggest a balanced homemade meal plan and feeding schedule.',
  'நாய்க்கு பசி இல்லாமல் இருந்தால் என்ன கவனிப்பு தேவை?',
]

const TRIAGE_FIELDS: Array<{ key: string; label: string }> = [
  { key: 'pet_type', label: 'Species / Visual Context' },
  { key: 'observations', label: 'Visual Observations' },
  { key: 'possible_conditions', label: 'Possible Conditions' },
  { key: 'severity', label: 'Severity Triage' },
  { key: 'confidence', label: 'Assessment Confidence' },
  { key: 'recommended_care', label: 'Recommended Home Care' },
  { key: 'vet_recommendation', label: 'When to See a Veterinarian' },
]

function severityVariant(severity?: string): 'emerald' | 'amber' | 'rose' | 'neutral' {
  const s = (severity ?? '').toLowerCase()
  if (s.includes('high') || s.includes('urgent') || s.includes('severe') || s.includes('emergency')) {
    return 'rose'
  }
  if (s.includes('moderate') || s.includes('medium') || s.includes('mild')) {
    return 'amber'
  }
  if (s.includes('low') || s.includes('normal')) {
    return 'emerald'
  }
  return 'neutral'
}

export function AIChatPage() {
  const { activePet } = usePets()
  const { showToast } = useToast()

  const [health, setHealth] = useState<SystemHealthStatus | null>(null)
  const [conversations, setConversations] = useState<ChatConversation[]>([])
  const [activeConvId, setActiveConvId] = useState<number | null>(null)
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [loadingSidebar, setLoadingSidebar] = useState(true)
  const [loadingMessages, setLoadingMessages] = useState(false)

  const [mode, setMode] = useState<ChatMode>('chat')
  const [inputText, setInputText] = useState('')
  const [attachment, setAttachment] = useState<PendingAttachment | null>(null)
  const [extractingMedia, setExtractingMedia] = useState(false)
  const [sending, setSending] = useState(false)
  const [streaming, setStreaming] = useState<StreamingState | null>(null)
  const [lastFailedPayload, setLastFailedPayload] = useState<string | null>(null)
  const [searchResults, setSearchResults] = useState<{
    query: string
    results: SearchResultItem[]
  } | null>(null)
  const [deleteTargetId, setDeleteTargetId] = useState<number | null>(null)

  const imageInputRef = useRef<HTMLInputElement>(null)
  const videoInputRef = useRef<HTMLInputElement>(null)
  const messagesEndRef = useRef<HTMLDivElement>(null)

  const scrollToBottom = useCallback(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [])

  useEffect(() => {
    scrollToBottom()
  }, [messages, streaming, searchResults, scrollToBottom])

  const loadHealthAndConversations = useCallback(async () => {
    setLoadingSidebar(true)
    try {
      const [status, list] = await Promise.all([
        chatService.healthCheck().catch(() => null),
        chatService.listConversations().catch(() => []),
      ])
      setHealth(status)
      setConversations(list)
    } finally {
      setLoadingSidebar(false)
    }
  }, [])

  useEffect(() => {
    void loadHealthAndConversations()
  }, [loadHealthAndConversations])

  const openConversation = async (id: number) => {
    setActiveConvId(id)
    setSearchResults(null)
    setLoadingMessages(true)
    try {
      const conv = await chatService.getConversation(id)
      setMessages(conv.messages ?? [])
    } catch (err) {
      showToast({ title: getApiErrorMessage(err, 'Unable to load conversation'), variant: 'error' })
    } finally {
      setLoadingMessages(false)
    }
  }

  const startNewChat = () => {
    setActiveConvId(null)
    setMessages([])
    setSearchResults(null)
    setLastFailedPayload(null)
  }

  const handleDeleteConversation = async () => {
    if (!deleteTargetId) return
    try {
      await chatService.deleteConversation(deleteTargetId)
      setConversations((prev) => prev.filter((c) => c.id !== deleteTargetId))
      if (activeConvId === deleteTargetId) {
        startNewChat()
      }
      showToast({ title: 'Conversation removed.', variant: 'success' })
    } catch (err) {
      showToast({ title: getApiErrorMessage(err, 'Could not delete conversation'), variant: 'error' })
    } finally {
      setDeleteTargetId(null)
    }
  }

  const handleImagePick = async (file?: File) => {
    if (!file) return
    if (!file.type.startsWith('image/')) {
      showToast({ title: 'Please select an image file (JPG, PNG, or WebP).', variant: 'error' })
      return
    }
    setExtractingMedia(true)
    try {
      const base64 = await resizeImageToBase64(file, 512, 0.84)
      setAttachment({
        kind: 'image',
        base64,
        previewDataUrl: `data:image/jpeg;base64,${base64}`,
        fileName: file.name,
      })
      setMode('chat')
    } catch (err) {
      showToast({ title: getApiErrorMessage(err, 'Failed to process selected image'), variant: 'error' })
    } finally {
      setExtractingMedia(false)
    }
  }

  const handleVideoPick = async (file?: File) => {
    if (!file) return
    setExtractingMedia(true)
    try {
      const storyboard = await extractVideoStoryboard(file)
      setAttachment({
        kind: 'video',
        base64: storyboard.storyboardBase64,
        previewDataUrl: storyboard.previewDataUrl,
        fileName: file.name,
        storyboard,
      })
      setMode('chat')
      showToast({
        title: `Extracted ${storyboard.frameCount} keyframes (${storyboard.durationSeconds}s) for visual triage.`,
        variant: 'success',
      })
    } catch (err) {
      showToast({ title: getApiErrorMessage(err, 'Failed to process selected video'), variant: 'error' })
    } finally {
      setExtractingMedia(false)
    }
  }

  const handleSend = async (overridePrompt?: string) => {
    const prompt = (overridePrompt ?? inputText).trim()
    if (!prompt && !attachment) return
    if (sending) return

    setLastFailedPayload(null)
    setSending(true)

    if (mode === 'search' && !attachment) {
      setSearchResults(null)
      try {
        const res = await chatService.search({ query: prompt, max_results: 5 })
        setSearchResults({ query: res.query, results: res.results })
        if (!overridePrompt) setInputText('')
      } catch (err) {
        showToast({ title: getApiErrorMessage(err, 'Veterinary web search failed'), variant: 'error' })
      } finally {
        setSending(false)
      }
      return
    }

    if (mode === 'nutrition' && !attachment) {
      const userMsg: ChatMessage = {
        id: Date.now(),
        conversation_id: activeConvId,
        sender: 'user',
        message: prompt,
        message_type: 'nutrition',
      }
      setMessages((prev) => [...prev, userMsg])
      if (!overridePrompt) setInputText('')
      setStreaming({ status: 'Generating tailored meal & ingredient plan...', partialText: '' })

      try {
        const res = await chatService.nutrition({
          query: prompt,
          pet_id: activePet?.id ?? null,
        })
        const aiMsg: ChatMessage = {
          id: res.message_id || Date.now() + 1,
          conversation_id: activeConvId,
          sender: 'assistant',
          message: res.message,
          message_type: 'nutrition',
          created_at: res.timestamp,
        }
        setMessages((prev) => [...prev, aiMsg])
      } catch (err) {
        setLastFailedPayload(prompt)
        showToast({ title: getApiErrorMessage(err, 'Nutrition AI request failed'), variant: 'error' })
      } finally {
        setStreaming(null)
        setSending(false)
      }
      return
    }

    const activeAtt = attachment
    const displayPrompt =
      prompt ||
      (activeAtt?.kind === 'video'
        ? 'Analyze these 4 video keyframes for pet movement, posture, or visible symptoms.'
        : 'Analyze this pet image for visible health signs and care recommendations.')

    const optimisticUserMsg: ChatMessage = {
      id: Date.now(),
      conversation_id: activeConvId,
      sender: 'user',
      message: displayPrompt,
      image_url: activeAtt?.previewDataUrl ?? null,
      message_type: activeAtt?.kind ?? 'text',
    }

    setMessages((prev) => [...prev, optimisticUserMsg])
    if (!overridePrompt) setInputText('')
    setAttachment(null)
    setStreaming({
      status: activeAtt
        ? 'Running Qwen3-VL multimodal visual inspection...'
        : 'Connecting to Qwen3-VL veterinary reasoning engine...',
      partialText: '',
    })

    const callbacks = {
      onStatus: (statusMsg: string) => {
        setStreaming((prev) => ({ status: statusMsg, partialText: prev?.partialText ?? '' }))
      },
      onDelta: (delta: string) => {
        setStreaming((prev) => ({
          status: prev?.status ?? 'Streaming response...',
          partialText: (prev?.partialText ?? '') + delta,
        }))
      },
    }

    try {
      let doneData: Record<string, unknown>

      if (activeAtt?.kind === 'image') {
        doneData = await chatService.streamImage(
          {
            image: activeAtt.base64,
            prompt: displayPrompt,
            pet_id: activePet?.id ?? null,
            conversation_id: activeConvId,
          },
          callbacks,
        )
      } else if (activeAtt?.kind === 'video' && activeAtt.storyboard) {
        doneData = await chatService.streamVideo(
          {
            storyboard_image: activeAtt.storyboard.storyboardBase64,
            prompt: displayPrompt,
            pet_id: activePet?.id ?? null,
            conversation_id: activeConvId,
            frame_count: activeAtt.storyboard.frameCount,
            duration_seconds: activeAtt.storyboard.durationSeconds,
            video_size_bytes: activeAtt.storyboard.videoSizeBytes,
          },
          callbacks,
        )
      } else {
        doneData = await chatService.streamChat(
          {
            message: displayPrompt,
            pet_id: activePet?.id ?? null,
            conversation_id: activeConvId,
          },
          callbacks,
        )
      }

      const returnedConvId =
        typeof doneData.conversation_id === 'number' ? doneData.conversation_id : activeConvId
      if (returnedConvId && returnedConvId !== activeConvId) {
        setActiveConvId(returnedConvId)
      }

      const assistantMsg: ChatMessage = {
        id: typeof doneData.message_id === 'number' ? doneData.message_id : Date.now() + 1,
        conversation_id: returnedConvId,
        sender: 'assistant',
        message: String(doneData.message ?? ''),
        image_url: typeof doneData.image_url === 'string' ? doneData.image_url : null,
        message_type: activeAtt?.kind ?? 'text',
        analysis_metadata:
          doneData.metadata && typeof doneData.metadata === 'object'
            ? (doneData.metadata as Record<string, string>)
            : null,
        sources: Array.isArray(doneData.sources)
          ? (doneData.sources as Array<{ title: string; url: string; source: string }>)
          : undefined,
        created_at: typeof doneData.timestamp === 'string' ? doneData.timestamp : undefined,
      }

      setMessages((prev) => [...prev, assistantMsg])
      chatService
        .listConversations()
        .then((list) => setConversations(list))
        .catch(() => undefined)
    } catch (err) {
      setLastFailedPayload(displayPrompt)
      showToast({ title: getApiErrorMessage(err, 'AI consultation could not be completed'), variant: 'error' })
    } finally {
      setStreaming(null)
      setSending(false)
    }
  }

  const aiRunning =
    health?.ai_service?.model_loaded || health?.ai_service?.status === 'online' || health?.ai_service?.status === 'healthy'

  return (
    <AppShell pageTitle="AI Care Assistant">
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
        {/* Conversation Sidebar */}
        <aside className="space-y-4 lg:col-span-4 xl:col-span-3">
          <Card className="space-y-4 p-5">
            <div className="flex items-center justify-between gap-2">
              <div className="flex items-center gap-2">
                <span className="inline-flex h-8 w-8 items-center justify-center rounded-xl bg-mint-soft text-emerald-primary">
                  <Sparkles className="h-4 w-4" />
                </span>
                <div>
                  <p className="text-xs font-bold uppercase tracking-wider text-ink-muted">SLM Engine</p>
                  <p className="text-xs font-bold text-ink-primary">
                    {health?.ai_service?.model || 'qwen3-vl:2b'}
                  </p>
                </div>
              </div>
              <Badge variant={aiRunning ? 'emerald' : 'amber'}>
                {aiRunning ? 'Online' : 'Offline'}
              </Badge>
            </div>

            {activePet ? (
              <div className="flex items-center gap-2 rounded-xl border border-border-subtle bg-soft-bg px-3 py-2 text-xs">
                <PawPrint className="h-3.5 w-3.5 shrink-0 text-emerald-primary" />
                <div className="min-w-0">
                  <p className="truncate font-semibold text-ink-primary">
                    Context: {activePet.name}
                  </p>
                  <p className="truncate text-[11px] text-ink-muted">
                    {activePet.species}
                    {activePet.breed ? ` • ${activePet.breed}` : ''}
                    {activePet.weight_kg ? ` • ${activePet.weight_kg} kg` : ''}
                  </p>
                </div>
              </div>
            ) : (
              <p className="rounded-xl bg-soft-bg px-3 py-2 text-[11px] text-ink-muted">
                No active pet selected — general veterinary triage mode active.
              </p>
            )}

            <Button className="w-full" size="sm" onClick={startNewChat}>
              <Plus className="h-4 w-4" />
              New Consultation
            </Button>
          </Card>

          <Card className="overflow-hidden p-0">
            <div className="flex items-center justify-between border-b border-border-subtle px-4 py-3">
              <span className="text-xs font-bold uppercase tracking-wider text-ink-muted">
                Conversations
              </span>
              <span className="text-[11px] font-semibold text-ink-muted">{conversations.length}</span>
            </div>

            <div className="max-h-72 overflow-y-auto divide-y divide-border-subtle lg:max-h-[420px]">
              {loadingSidebar ? (
                <div className="space-y-2 p-3">
                  <Skeleton className="h-10 w-full" />
                  <Skeleton className="h-10 w-full" />
                </div>
              ) : conversations.length === 0 ? (
                <div className="p-5 text-center text-xs text-ink-muted">
                  No saved consultations yet. Ask a question to begin.
                </div>
              ) : (
                conversations.map((conv) => {
                  const selected = conv.id === activeConvId
                  return (
                    <div
                      key={conv.id}
                      className={`group flex items-center justify-between gap-2 px-3.5 py-2.5 text-left transition-colors ${
                        selected ? 'bg-mint-soft/70' : 'hover:bg-soft-bg'
                      }`}
                    >
                      <button
                        type="button"
                        onClick={() => void openConversation(conv.id)}
                        className="min-w-0 flex-1 text-left cursor-pointer"
                      >
                        <div className="flex items-center gap-1.5">
                          <MessageSquare className="h-3.5 w-3.5 shrink-0 text-emerald-primary" />
                          <p className="truncate text-xs font-semibold text-ink-primary">
                            {conv.title || 'Pet Consultation'}
                          </p>
                        </div>
                        <p className="mt-0.5 truncate text-[11px] text-ink-muted">
                          {conv.language === 'tamil' ? 'தமிழ் / Bilingual' : 'English'}
                          {conv.message_count ? ` • ${conv.message_count} msgs` : ''}
                        </p>
                      </button>
                      <button
                        type="button"
                        onClick={() => setDeleteTargetId(conv.id)}
                        aria-label={`Delete ${conv.title}`}
                        className="rounded-lg p-1 text-ink-muted opacity-70 hover:bg-alert-rose-soft hover:text-alert-rose group-hover:opacity-100 cursor-pointer"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  )
                })
              )}
            </div>
          </Card>
        </aside>

        {/* Main Chat / Vision / Search Panel */}
        <section className="flex flex-col gap-4 lg:col-span-8 xl:col-span-9">
          {/* Mode Bar */}
          <Card className="flex flex-wrap items-center justify-between gap-2 p-3">
            <div className="flex flex-wrap items-center gap-1.5">
              <button
                type="button"
                onClick={() => setMode('chat')}
                className={`inline-flex items-center gap-1.5 rounded-xl px-3 py-1.5 text-xs font-semibold transition-colors cursor-pointer ${
                  mode === 'chat'
                    ? 'bg-emerald-primary text-white'
                    : 'text-ink-secondary hover:bg-soft-bg'
                }`}
              >
                <Bot className="h-3.5 w-3.5" />
                Chat & Vision Triage
              </button>
              <button
                type="button"
                onClick={() => setMode('nutrition')}
                className={`inline-flex items-center gap-1.5 rounded-xl px-3 py-1.5 text-xs font-semibold transition-colors cursor-pointer ${
                  mode === 'nutrition'
                    ? 'bg-emerald-primary text-white'
                    : 'text-ink-secondary hover:bg-soft-bg'
                }`}
              >
                <Utensils className="h-3.5 w-3.5" />
                Meal Planner AI
              </button>
              <button
                type="button"
                onClick={() => setMode('search')}
                className={`inline-flex items-center gap-1.5 rounded-xl px-3 py-1.5 text-xs font-semibold transition-colors cursor-pointer ${
                  mode === 'search'
                    ? 'bg-emerald-primary text-white'
                    : 'text-ink-secondary hover:bg-soft-bg'
                }`}
              >
                <Globe className="h-3.5 w-3.5" />
                Vet Web Search
              </button>
            </div>
            <div className="flex items-center gap-1.5 text-[11px] font-medium text-ink-muted">
              <Languages className="h-3.5 w-3.5 text-emerald-primary" />
              <span>English & தமிழ் auto-detected</span>
            </div>
          </Card>

          {/* Messages Viewport */}
          <Card className="flex min-h-[460px] max-h-[64vh] flex-col justify-between gap-4 overflow-hidden p-5">
            <div className="flex-1 space-y-4 overflow-y-auto pr-1">
              {loadingMessages ? (
                <div className="space-y-3 py-4">
                  <Skeleton className="h-16 w-3/4" />
                  <Skeleton className="ml-auto h-12 w-2/3" />
                  <Skeleton className="h-24 w-4/5" />
                </div>
              ) : messages.length === 0 && !streaming && !searchResults ? (
                <div className="flex flex-col items-center justify-center py-10 text-center">
                  <div className="flex h-14 w-14 items-center justify-center rounded-2xl bg-mint-soft text-emerald-primary">
                    <Bot className="h-7 w-7" />
                  </div>
                  <h2 className="mt-4 text-lg font-bold text-ink-primary">
                    Multimodal Veterinary Care Assistant
                  </h2>
                  <p className="mt-1 max-w-lg text-sm text-ink-secondary leading-relaxed">
                    Ask symptoms or nutrition questions in English or Tamil (தமிழ்), attach a skin or eye
                    photo, or upload a short movement video (up to 50 MB) for automated 4-frame keyframe analysis.
                  </p>
                  <div className="mt-6 grid w-full max-w-2xl grid-cols-1 gap-2 sm:grid-cols-2">
                    {SUGGESTED_PROMPTS.map((q) => (
                      <button
                        key={q}
                        type="button"
                        onClick={() => void handleSend(q)}
                        className="rounded-xl border border-border-subtle bg-soft-bg p-3 text-left text-xs font-medium text-ink-primary hover:border-emerald-primary hover:bg-mint-soft/40 transition-colors cursor-pointer"
                      >
                        {q}
                      </button>
                    ))}
                  </div>
                </div>
              ) : (
                <>
                  {messages.map((msg) => {
                    const isUser = msg.sender === 'user'
                    const resolvedImg = resolveAssetUrl(msg.image_url)
                    const meta = msg.analysis_metadata
                    const hasStructuredMeta =
                      meta && Object.values(meta).some((v) => typeof v === 'string' && v.trim().length > 0)

                    return (
                      <div
                        key={msg.id}
                        className={`flex gap-3 ${isUser ? 'flex-row-reverse' : 'flex-row'}`}
                      >
                        <div
                          className={`mt-1 flex h-8 w-8 shrink-0 items-center justify-center rounded-xl ${
                            isUser
                              ? 'bg-emerald-primary text-white'
                              : 'bg-mint-soft text-emerald-dark'
                          }`}
                        >
                          {isUser ? <User className="h-4 w-4" /> : <Bot className="h-4 w-4" />}
                        </div>

                        <div
                          className={`max-w-[85%] space-y-2.5 rounded-2xl px-4 py-3 text-sm leading-relaxed ${
                            isUser
                              ? 'bg-emerald-primary text-white rounded-tr-sm'
                              : 'border border-border-subtle bg-soft-bg text-ink-primary rounded-tl-sm'
                          }`}
                        >
                          {resolvedImg && (
                            <img
                              src={resolvedImg}
                              alt="Uploaded visual analysis preview"
                              className="max-h-56 w-auto rounded-xl border border-white/20 object-cover"
                            />
                          )}

                          <div className="whitespace-pre-wrap break-words font-sans">{msg.message}</div>

                          {hasStructuredMeta && meta && (
                            <div className="mt-2 space-y-2 rounded-xl border border-border-subtle bg-warm-pearl p-3 text-xs text-ink-primary">
                              <div className="flex items-center justify-between gap-2 border-b border-border-subtle pb-2">
                                <span className="font-bold text-emerald-dark">
                                  Structured Clinical Triage
                                </span>
                                {meta.severity && (
                                  <Badge variant={severityVariant(meta.severity)}>
                                    {meta.severity}
                                  </Badge>
                                )}
                              </div>
                              <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                                {TRIAGE_FIELDS.filter((f) => meta[f.key]?.trim()).map((field) => (
                                  <div
                                    key={field.key}
                                    className={
                                      field.key === 'recommended_care' || field.key === 'vet_recommendation'
                                        ? 'sm:col-span-2'
                                        : ''
                                    }
                                  >
                                    <p className="text-[10px] font-bold uppercase tracking-wider text-ink-muted">
                                      {field.label}
                                    </p>
                                    <p className="mt-0.5 text-xs text-ink-primary leading-relaxed">
                                      {meta[field.key]}
                                    </p>
                                  </div>
                                ))}
                              </div>
                            </div>
                          )}

                          {msg.sources && msg.sources.length > 0 && (
                            <div className="pt-1">
                              <p className="mb-1.5 text-[10px] font-bold uppercase tracking-wider text-ink-muted">
                                Verified Veterinary Sources
                              </p>
                              <div className="flex flex-wrap gap-1.5">
                                {msg.sources.map((src, i) => (
                                  <a
                                    key={`${src.url}-${i}`}
                                    href={src.url}
                                    target="_blank"
                                    rel="noopener noreferrer"
                                    className="inline-flex items-center gap-1 rounded-full border border-border-subtle bg-warm-pearl px-2.5 py-1 text-[11px] font-medium text-emerald-primary hover:bg-mint-soft"
                                  >
                                    <span className="max-w-[180px] truncate">{src.title || src.source}</span>
                                    <ExternalLink className="h-3 w-3 shrink-0" />
                                  </a>
                                ))}
                              </div>
                            </div>
                          )}
                        </div>
                      </div>
                    )
                  })}

                  {/* Streaming Active Message */}
                  {streaming && (
                    <div className="flex gap-3">
                      <div className="mt-1 flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-mint-soft text-emerald-dark">
                        <Loader2 className="h-4 w-4 animate-spin" />
                      </div>
                      <div className="max-w-[85%] space-y-2 rounded-2xl rounded-tl-sm border border-border-subtle bg-soft-bg px-4 py-3 text-sm leading-relaxed text-ink-primary">
                        <p className="flex items-center gap-1.5 text-xs font-semibold text-emerald-primary">
                          <Sparkles className="h-3.5 w-3.5" />
                          <span>{streaming.status}</span>
                        </p>
                        {streaming.partialText && (
                          <div className="whitespace-pre-wrap break-words font-sans">
                            {streaming.partialText}
                          </div>
                        )}
                      </div>
                    </div>
                  )}

                  {/* Standalone Web Search Results */}
                  {searchResults && (
                    <div className="space-y-3 rounded-2xl border border-border-subtle bg-soft-bg p-4">
                      <div className="flex items-center justify-between gap-2">
                        <div className="flex items-center gap-2">
                          <CheckCircle2 className="h-4 w-4 text-emerald-primary" />
                          <p className="text-xs font-bold text-ink-primary">
                            Veterinary Search: &ldquo;{searchResults.query}&rdquo;
                          </p>
                        </div>
                        <Badge variant="sky">{searchResults.results.length} sources</Badge>
                      </div>
                      {searchResults.results.length === 0 ? (
                        <p className="text-xs text-ink-muted">No external references matched that query.</p>
                      ) : (
                        <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
                          {searchResults.results.map((item, idx) => (
                            <a
                              key={`${item.url}-${idx}`}
                              href={item.url}
                              target="_blank"
                              rel="noopener noreferrer"
                              className="flex flex-col justify-between rounded-xl border border-border-subtle bg-warm-pearl p-3 hover:border-emerald-primary transition-colors"
                            >
                              <div>
                                <p className="text-xs font-bold text-emerald-dark line-clamp-2">
                                  {item.title}
                                </p>
                                {item.snippet && (
                                  <p className="mt-1 text-[11px] text-ink-secondary line-clamp-3">
                                    {item.snippet}
                                  </p>
                                )}
                              </div>
                              <p className="mt-2 inline-flex items-center gap-1 text-[10px] font-semibold text-emerald-primary">
                                <span>{item.source}</span>
                                <ExternalLink className="h-3 w-3" />
                              </p>
                            </a>
                          ))}
                        </div>
                      )}
                    </div>
                  )}

                  {lastFailedPayload && (
                    <div className="flex items-center justify-between gap-3 rounded-xl border border-alert-rose/40 bg-alert-rose-soft px-3.5 py-2.5 text-xs text-alert-rose">
                      <div className="flex items-center gap-2">
                        <AlertTriangle className="h-4 w-4 shrink-0" />
                        <span>The previous AI response did not complete.</span>
                      </div>
                      <Button
                        size="sm"
                        variant="secondary"
                        onClick={() => void handleSend(lastFailedPayload)}
                      >
                        <RefreshCw className="h-3.5 w-3.5" />
                        Retry
                      </Button>
                    </div>
                  )}
                </>
              )}
              <div ref={messagesEndRef} />
            </div>

            {/* Attachment Preview & Composer */}
            <div className="space-y-3 border-t border-border-subtle pt-3">
              {attachment && (
                <div className="flex items-center justify-between gap-3 rounded-xl border border-border-subtle bg-soft-bg p-2.5">
                  <div className="flex items-center gap-3 min-w-0">
                    <img
                      src={attachment.previewDataUrl}
                      alt={attachment.fileName}
                      className="h-14 w-14 rounded-lg object-cover border border-border-subtle"
                    />
                    <div className="min-w-0">
                      <p className="truncate text-xs font-bold text-ink-primary">
                        {attachment.kind === 'video' ? '2x2 Keyframe Storyboard Ready' : 'Image Ready'}
                      </p>
                      <p className="truncate text-[11px] text-ink-muted">
                        {attachment.fileName}
                        {attachment.storyboard
                          ? ` • ${attachment.storyboard.frameCount} frames • ${attachment.storyboard.durationSeconds}s`
                          : ''}
                      </p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => setAttachment(null)}
                    aria-label="Remove attachment"
                    className="rounded-lg p-1.5 text-ink-muted hover:bg-warm-pearl hover:text-alert-rose cursor-pointer"
                  >
                    <X className="h-4 w-4" />
                  </button>
                </div>
              )}

              <form
                onSubmit={(e) => {
                  e.preventDefault()
                  void handleSend()
                }}
                className="flex items-end gap-2"
              >
                <input
                  ref={imageInputRef}
                  type="file"
                  accept="image/*"
                  className="hidden"
                  onChange={(e) => {
                    void handleImagePick(e.target.files?.[0])
                    e.target.value = ''
                  }}
                />
                <input
                  ref={videoInputRef}
                  type="file"
                  accept="video/*"
                  className="hidden"
                  onChange={(e) => {
                    void handleVideoPick(e.target.files?.[0])
                    e.target.value = ''
                  }}
                />

                <Button
                  type="button"
                  variant="secondary"
                  size="sm"
                  title="Attach pet photo for vision analysis"
                  disabled={sending || extractingMedia}
                  onClick={() => imageInputRef.current?.click()}
                >
                  <ImagePlus className="h-4 w-4" />
                </Button>
                <Button
                  type="button"
                  variant="secondary"
                  size="sm"
                  title="Attach short video (<= 50 MB) for keyframe analysis"
                  disabled={sending || extractingMedia}
                  onClick={() => videoInputRef.current?.click()}
                >
                  {extractingMedia ? (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  ) : (
                    <Film className="h-4 w-4" />
                  )}
                </Button>

                <textarea
                  rows={2}
                  value={inputText}
                  onChange={(e) => setInputText(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' && !e.shiftKey) {
                      e.preventDefault()
                      void handleSend()
                    }
                  }}
                  placeholder={
                    mode === 'search'
                      ? 'Search veterinary articles & trusted sources...'
                      : mode === 'nutrition'
                        ? 'Ask for custom meal recipes, ingredients, or portion sizing...'
                        : 'Ask about symptoms, diet, care in English or தமிழ்...'
                  }
                  className="min-h-[44px] flex-1 resize-none rounded-xl border border-border-subtle bg-pure-white px-3.5 py-2.5 text-sm text-ink-primary placeholder:text-ink-muted focus:border-emerald-primary focus:outline-none focus:ring-2 focus:ring-emerald-primary/15"
                />

                <Button
                  type="submit"
                  loading={sending}
                  disabled={(!inputText.trim() && !attachment) || extractingMedia}
                >
                  <Send className="h-4 w-4" />
                  <span className="hidden sm:inline">Send</span>
                </Button>
              </form>
            </div>
          </Card>

          <p className="text-[11px] text-ink-muted">
            Clinical disclaimer: AI responses provide preliminary pet care triage and educational
            information only. Always consult a licensed veterinarian for urgent or worsening symptoms.
          </p>
        </section>
      </div>

      <Dialog
        open={deleteTargetId !== null}
        onClose={() => setDeleteTargetId(null)}
        title="Delete Conversation?"
        description="This permanently removes the messages in this AI consultation thread."
        footer={
          <>
            <Button variant="ghost" onClick={() => setDeleteTargetId(null)}>
              Cancel
            </Button>
            <Button variant="danger" onClick={() => void handleDeleteConversation()}>
              Delete
            </Button>
          </>
        }
      >
        <p className="text-sm text-ink-secondary">
          Are you sure you want to remove this consultation from your history?
        </p>
      </Dialog>
    </AppShell>
  )
}
