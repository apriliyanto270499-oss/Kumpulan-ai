/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

import React, { Suspense, lazy, useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertCircle,
  BookOpen,
  Check,
  ChevronDown,
  Command,
  Copy,
  Download,
  ExternalLink,
  FileAudio,
  FileCode2,
  FileSpreadsheet,
  FileText,
  FileVideo,
  Film,
  Globe,
  HelpCircle,
  Image as ImageIcon,
  KeyRound,
  Languages,
  Layers,
  Menu,
  MessageSquare,
  Mic,
  MicOff,
  Moon,
  Paperclip,
  Pencil,
  Plus,
  RefreshCw,
  Search,
  Send,
  Shield,
  SlidersHorizontal,
  Square,
  Sun,
  Trash2,
  Upload,
  Volume2,
  X,
} from 'lucide-react';
import MarkdownRenderer from './components/MarkdownRenderer';
import { OfflineIndicator } from './components/OfflineIndicator';
import { PWAInstallButton } from './components/PWAInstallButton';
import type { PickerFilter } from './components/ModelPickerModal';
import { apiUrl } from './lib/api';

const AnimationStudio = lazy(() => import('./components/AnimationStudio'));
const ApiKeyModal = lazy(() => import('./components/ApiKeyModal'));
const CommandPaletteModal = lazy(() => import('./components/CommandPaletteModal'));
const ImageStudio = lazy(() => import('./components/ImageStudio'));
const ModelPickerModal = lazy(() => import('./components/ModelPickerModal'));
const PromptTemplatesModal = lazy(() => import('./components/PromptTemplatesModal'));
const QuickGuideModal = lazy(() => import('./components/QuickGuideModal'));
const SystemPromptModal = lazy(() => import('./components/SystemPromptModal'));
const VoiceStudio = lazy(() => import('./components/VoiceStudio'));
import {
  ACCEPTED_FILE_TYPES,
  AI_PROVIDERS,
  ApiKeysState,
  AppView,
  Attachment,
  CHAT_FOLDERS,
  ChatFolderId,
  ChatMessage,
  ChatSession,
  DEFAULT_API_KEYS,
  DEFAULT_USER_PROFILE,
  MessagePart,
  ModelTarget,
  ParallelReply,
  ProviderId,
  TEXT_EXT_SET,
  UserProfile,
  WebSource,
  buildEffectiveSystemInstruction,
  estimateTokens,
  formatBytes,
  getModelDisplayName,
  getProviderApiKey,
  isProviderReady,
} from './types';

const MAX_FILE_SIZE_BYTES = 15 * 1024 * 1024; // 15 MB

const STORAGE_KEYS = {
  apiKeys: 'kumpulan_ai_keys_v2',
  legacyApiKeys: 'omnichat_api_keys',
  sessions: 'kumpulan_ai_sessions_v2',
  theme: 'kumpulan_ai_theme',
  profile: 'kumpulan_ai_profile_v1',
  preferences: 'kumpulan_ai_prefs_v1',
};

function createEmptySession(
  provider: ProviderId = 'gemini',
  model = 'gemini-helium',
  systemInstruction = 'Anda adalah Kumpulan AI, asisten cerdas yang ramah, jelas, dan ringkas dalam Bahasa Indonesia.'
): ChatSession {
  return {
    id: `session_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
    title: 'Obrolan Baru',
    model,
    provider,
    parallelMode: false,
    selectedTargets: [
      { provider: 'gemini', model: 'gemini-helium' },
      { provider: 'groq', model: 'llama-3.3-70b-versatile' },
    ],
    systemInstruction,
    messages: [],
    createdAt: Date.now(),
    updatedAt: Date.now(),
  };
}

function BrandMark() {
  return (
    <svg
      width="28"
      height="28"
      viewBox="0 0 28 28"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
      className="shrink-0"
    >
      <rect width="28" height="28" rx="8" fill="#0EA5E9" fillOpacity="0.14" />
      <rect x="0.75" y="0.75" width="26.5" height="26.5" rx="7.25" stroke="#0EA5E9" strokeOpacity="0.45" strokeWidth="1.5" />
      <path
        d="M14 6.5L20.5 10.25V17.75L14 21.5L7.5 17.75V10.25L14 6.5Z"
        stroke="currentColor"
        strokeWidth="1.6"
        strokeLinejoin="round"
        className="text-sky-600 dark:text-sky-400"
      />
      <circle cx="14" cy="14" r="2.2" fill="currentColor" className="text-sky-600 dark:text-sky-300" />
    </svg>
  );
}

function FileIcon({ mimeType, name, className = 'w-4 h-4' }: { mimeType?: string; name?: string; className?: string }) {
  const mime = (mimeType || '').toLowerCase();
  const ext = (name || '').split('.').pop()?.toLowerCase() || '';

  if (mime.startsWith('image/')) return <ImageIcon className={`${className} text-sky-500`} />;
  if (mime.startsWith('audio/')) return <FileAudio className={`${className} text-violet-500`} />;
  if (mime.startsWith('video/')) return <FileVideo className={`${className} text-indigo-500`} />;
  if (['csv', 'tsv', 'xlsx', 'xls'].includes(ext) || mime.includes('csv')) {
    return <FileSpreadsheet className={`${className} text-emerald-500`} />;
  }
  if (
    ['js', 'jsx', 'ts', 'tsx', 'py', 'java', 'go', 'rs', 'php', 'sql', 'html', 'css', 'json', 'xml', 'yaml', 'yml', 'sh'].includes(ext)
  ) {
    return <FileCode2 className={`${className} text-amber-500`} />;
  }
  return <FileText className={`${className} text-sky-500`} />;
}

export default function App() {
  const [darkMode, setDarkMode] = useState<boolean>(() => {
    const saved = localStorage.getItem(STORAGE_KEYS.theme);
    return saved ? saved === 'dark' : true;
  });

  const [hasServerGeminiKey, setHasServerGeminiKey] = useState(true);

  const [apiKeys, setApiKeys] = useState<ApiKeysState>(() => {
    const saved = localStorage.getItem(STORAGE_KEYS.apiKeys);
    if (saved) {
      try {
        const parsed = JSON.parse(saved);
        return {
          ...DEFAULT_API_KEYS,
          ...parsed,
          extraKeys: parsed?.extraKeys && typeof parsed.extraKeys === 'object' ? parsed.extraKeys : {},
        };
      } catch {
        // fallback
      }
    }
    const legacy = localStorage.getItem(STORAGE_KEYS.legacyApiKeys);
    if (legacy) {
      try {
        const parsed = JSON.parse(legacy);
        return {
          ...DEFAULT_API_KEYS,
          ...parsed,
          extraKeys: parsed?.extraKeys && typeof parsed.extraKeys === 'object' ? parsed.extraKeys : {},
        };
      } catch {
        // fallback
      }
    }
    return DEFAULT_API_KEYS;
  });

  const [sessions, setSessions] = useState<ChatSession[]>(() => {
    const saved = localStorage.getItem(STORAGE_KEYS.sessions);
    if (saved) {
      try {
        const parsed = JSON.parse(saved);
        if (Array.isArray(parsed) && parsed.length > 0) return parsed;
      } catch {
        // fallback
      }
    }
    return [createEmptySession()];
  });

  const [currentSessionId, setCurrentSessionId] = useState<string>(() => sessions[0]?.id || '');
  const [inputMessage, setInputMessage] = useState('');
  const [attachments, setAttachments] = useState<Attachment[]>([]);
  const [fileNotice, setFileNotice] = useState<string | null>(null);
  const [isDragging, setIsDragging] = useState(false);

  const [isGenerating, setIsGenerating] = useState(false);
  const [streamingText, setStreamingText] = useState('');
  const [parallelLiveReplies, setParallelLiveReplies] = useState<ParallelReply[] | null>(null);

  const [searchTerm, setSearchTerm] = useState('');
  const [sidebarOpen, setSidebarOpen] = useState<boolean>(() =>
    typeof window !== 'undefined' ? window.innerWidth >= 1024 : true
  );

  const [activeView, setActiveView] = useState<AppView>('chat');
  const [voiceDraftScript, setVoiceDraftScript] = useState('');
  const [folderFilter, setFolderFilter] = useState<'all' | ChatFolderId>('all');

  const [userProfile, setUserProfile] = useState<UserProfile>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEYS.profile);
      if (saved) return { ...DEFAULT_USER_PROFILE, ...JSON.parse(saved) };
    } catch {
      // ignore
    }
    return DEFAULT_USER_PROFILE;
  });

  const [useWebSearch, setUseWebSearch] = useState<boolean>(() => {
    try {
      const saved = JSON.parse(localStorage.getItem(STORAGE_KEYS.preferences) || '{}');
      return Boolean(saved.useWebSearch);
    } catch {
      return false;
    }
  });
  const [autoFallback, setAutoFallback] = useState<boolean>(() => {
    try {
      const saved = JSON.parse(localStorage.getItem(STORAGE_KEYS.preferences) || '{}');
      return saved.autoFallback !== false;
    } catch {
      return true;
    }
  });

  const [isListening, setIsListening] = useState(false);
  const recognitionRef = useRef<any>(null);
  const restoreInputRef = useRef<HTMLInputElement>(null);

  const [showApiKeysModal, setShowApiKeysModal] = useState(false);
  const [apiKeysSearch, setApiKeysSearch] = useState('');
  const [showModelModal, setShowModelModal] = useState(false);
  const [modelPickerFilter, setModelPickerFilter] = useState<PickerFilter>('all');
  const [showSystemPromptModal, setShowSystemPromptModal] = useState(false);
  const [systemModalTab, setSystemModalTab] = useState<'session' | 'profile'>('session');
  const [showQuickGuide, setShowQuickGuide] = useState(false);
  const [showTemplatesModal, setShowTemplatesModal] = useState(false);
  const [showCommandPalette, setShowCommandPalette] = useState(false);
  const [showExportMenu, setShowExportMenu] = useState(false);
  const [copiedMsgId, setCopiedMsgId] = useState<string | null>(null);
  const [statusToast, setStatusToast] = useState<string | null>(null);

  const showToast = (msg: string) => {
    setStatusToast(msg);
    setTimeout(() => setStatusToast((prev) => (prev === msg ? null : prev)), 3500);
  };

  const openApiKeysModal = (searchQuery?: string) => {
    setApiKeysSearch(searchQuery || '');
    setShowApiKeysModal(true);
  };

  const openModelPicker = (filter: PickerFilter = 'all') => {
    setModelPickerFilter(filter);
    setShowModelModal(true);
  };

  const openSystemModal = (tab: 'session' | 'profile' = 'session') => {
    setSystemModalTab(tab);
    setShowSystemPromptModal(true);
  };

  const messagesEndRef = useRef<HTMLDivElement>(null);
  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const imageInputRef = useRef<HTMLInputElement>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);
  const abortControllersRef = useRef<AbortController[]>([]);
  const dragCounterRef = useRef(0);

  // Sync Tailwind v4 class-based dark mode on <html>
  useEffect(() => {
    const root = document.documentElement;
    if (darkMode) root.classList.add('dark');
    else root.classList.remove('dark');
    localStorage.setItem(STORAGE_KEYS.theme, darkMode ? 'dark' : 'light');
  }, [darkMode]);

  // Check if built-in server Gemini key exists
  useEffect(() => {
    fetch(apiUrl('/api/status'))
      .then((r) => r.json())
      .then((d) => {
        if (typeof d?.hasServerGeminiKey === 'boolean') {
          setHasServerGeminiKey(d.hasServerGeminiKey);
        }
      })
      .catch(() => {});
  }, []);

  // Persist sessions & keys
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.sessions, JSON.stringify(sessions));
    } catch {
      // Ignore quota exceeded if huge attachments were stored
    }
  }, [sessions]);

  useEffect(() => {
    localStorage.setItem(STORAGE_KEYS.apiKeys, JSON.stringify(apiKeys));
  }, [apiKeys]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.profile, JSON.stringify(userProfile));
    } catch {
      // ignore
    }
  }, [userProfile]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEYS.preferences, JSON.stringify({ useWebSearch, autoFallback }));
    } catch {
      // ignore
    }
  }, [useWebSearch, autoFallback]);

  // Global Ctrl+K / Cmd+K shortcut for Command Palette
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setShowCommandPalette((prev) => !prev);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, []);

  // Cleanup speech recognition on unmount
  useEffect(() => {
    return () => {
      try {
        recognitionRef.current?.stop();
      } catch {
        // ignore
      }
    };
  }, []);

  // Scroll to bottom smoothly when new content arrives
  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [sessions, currentSessionId, streamingText, parallelLiveReplies]);

  // Auto-resize composer textarea
  useEffect(() => {
    const el = textareaRef.current;
    if (!el) return;
    el.style.height = 'auto';
    el.style.height = `${Math.min(el.scrollHeight, 160)}px`;
  }, [inputMessage]);

  const currentSession = sessions.find((s) => s.id === currentSessionId) || sessions[0];
  const readyProviderCount = AI_PROVIDERS.filter((p) =>
    isProviderReady(p.id, apiKeys, hasServerGeminiKey)
  ).length;

  const updateCurrentSession = (updater: (session: ChatSession) => ChatSession) => {
    setSessions((prev) =>
      prev.map((s) => (s.id === currentSession.id ? updater(s) : s))
    );
  };

  const handleCreateNewChat = () => {
    const fresh = createEmptySession(
      currentSession?.provider || 'gemini',
      currentSession?.model || 'gemini-helium',
      currentSession?.systemInstruction
    );
    fresh.parallelMode = currentSession?.parallelMode || false;
    fresh.selectedTargets = currentSession?.selectedTargets;
    fresh.folder = folderFilter === 'all' ? 'umum' : folderFilter;
    setSessions((prev) => [fresh, ...prev]);
    setCurrentSessionId(fresh.id);
    setAttachments([]);
    setFileNotice(null);
    if (window.innerWidth < 1024) setSidebarOpen(false);
  };

  const handleDeleteSession = (id: string, e: React.MouseEvent) => {
    e.stopPropagation();
    const next = sessions.filter((s) => s.id !== id);
    if (next.length === 0) {
      const fresh = createEmptySession();
      setSessions([fresh]);
      setCurrentSessionId(fresh.id);
    } else {
      setSessions(next);
      if (currentSessionId === id) {
        setCurrentSessionId(next[0].id);
      }
    }
  };

  const processFiles = (fileList: FileList | File[]) => {
    const files = Array.from(fileList);
    if (files.length === 0) return;

    let rejectedCount = 0;

    files.forEach((file) => {
      if (file.size > MAX_FILE_SIZE_BYTES) {
        rejectedCount++;
        return;
      }

      const ext = file.name.split('.').pop()?.toLowerCase() || '';
      const mime = file.type || '';
      const isImage = mime.startsWith('image/');
      const isAudio = mime.startsWith('audio/');
      const isVideo = mime.startsWith('video/');
      const isPdf = mime === 'application/pdf' || ext === 'pdf';
      const isText =
        mime.startsWith('text/') ||
        TEXT_EXT_SET.has(ext) ||
        ['application/json', 'application/xml', 'application/javascript', 'application/csv'].includes(mime);

      const attType: Attachment['type'] = isImage
        ? 'image'
        : isAudio
        ? 'audio'
        : isVideo
        ? 'video'
        : isPdf
        ? 'document'
        : 'file';

      const base64Reader = new FileReader();
      base64Reader.onload = () => {
        const result = String(base64Reader.result || '');
        const base64Data = result.includes(',') ? result.split(',')[1] : '';

        const finishAdd = (textContent?: string) => {
          setAttachments((prev) => [
            ...prev,
            {
              id: `att_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
              name: file.name,
              type: attType,
              mimeType: mime || (isImage ? 'image/jpeg' : isPdf ? 'application/pdf' : 'text/plain'),
              data: base64Data,
              textContent,
              size: file.size,
            },
          ]);
        };

        if (isText && !isPdf && !isImage) {
          const textReader = new FileReader();
          textReader.onload = () => {
            const rawText = String(textReader.result || '');
            finishAdd(rawText.slice(0, 180_000));
          };
          textReader.onerror = () => finishAdd();
          textReader.readAsText(file);
        } else {
          finishAdd();
        }
      };
      base64Reader.readAsDataURL(file);
    });

    if (rejectedCount > 0) {
      setFileNotice(`${rejectedCount} file dilewati karena melebihi batas 15 MB.`);
      setTimeout(() => setFileNotice(null), 5000);
    } else {
      setFileNotice(null);
    }
  };

  const handleFileInputChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    if (e.target.files) processFiles(e.target.files);
    e.target.value = '';
  };

  const handlePaste = (e: React.ClipboardEvent<HTMLTextAreaElement>) => {
    const items = e.clipboardData?.files;
    if (items && items.length > 0) {
      e.preventDefault();
      processFiles(items);
    }
  };

  const handleDragEnter = (e: React.DragEvent) => {
    e.preventDefault();
    dragCounterRef.current += 1;
    if (e.dataTransfer?.types.includes('Files')) {
      setIsDragging(true);
    }
  };

  const handleDragLeave = (e: React.DragEvent) => {
    e.preventDefault();
    dragCounterRef.current -= 1;
    if (dragCounterRef.current <= 0) {
      dragCounterRef.current = 0;
      setIsDragging(false);
    }
  };

  const handleDragOver = (e: React.DragEvent) => {
    e.preventDefault();
  };

  const handleDrop = (e: React.DragEvent) => {
    e.preventDefault();
    dragCounterRef.current = 0;
    setIsDragging(false);
    if (e.dataTransfer?.files && e.dataTransfer.files.length > 0) {
      processFiles(e.dataTransfer.files);
    }
  };

  const buildRequestHeaders = (provider?: ProviderId): Record<string, string> => {
    const headers: Record<string, string> = { 'Content-Type': 'application/json' };
    if (provider) {
      const providerKey = getProviderApiKey(provider, apiKeys).trim();
      if (providerKey) headers['x-provider-key'] = providerKey;
    }
    if (apiKeys.gemini.trim()) headers['x-gemini-key'] = apiKeys.gemini.trim();
    if (apiKeys.openai.trim()) headers['x-openai-key'] = apiKeys.openai.trim();
    if (apiKeys.anthropic.trim()) headers['x-anthropic-key'] = apiKeys.anthropic.trim();
    if (apiKeys.groq.trim()) headers['x-groq-key'] = apiKeys.groq.trim();
    if (apiKeys.deepseek.trim()) headers['x-deepseek-key'] = apiKeys.deepseek.trim();
    if (apiKeys.huggingface.trim()) headers['x-hf-token'] = apiKeys.huggingface.trim();
    if (apiKeys.customKey.trim()) headers['x-custom-key'] = apiKeys.customKey.trim();
    if (apiKeys.customEndpoint.trim()) headers['x-custom-endpoint'] = apiKeys.customEndpoint.trim();
    return headers;
  };

  const streamSingleTarget = async (
    target: ModelTarget,
    historyMessages: ChatMessage[],
    systemInstruction: string | undefined,
    signal: AbortSignal,
    onDelta: (fullText: string) => void,
    enableWebSearch = false
  ): Promise<{ text: string; sources: WebSource[] }> => {
    const resolvedModel =
      target.provider === 'custom'
        ? apiKeys.customModel.trim() || target.model
        : target.model;

    const payloadMessages = historyMessages.map((m) => ({
      role: m.role,
      content: m.parallelReplies
        ? m.parallelReplies[0]?.content || ''
        : m.content,
    }));

    const res = await fetch(apiUrl('/api/chat'), {
      method: 'POST',
      headers: buildRequestHeaders(target.provider),
      body: JSON.stringify({
        provider: target.provider,
        model: resolvedModel,
        messages: payloadMessages,
        systemInstruction,
        stream: true,
        useWebSearch: enableWebSearch,
      }),
      signal,
    });

    if (!res.ok) {
      const rawText = await res.text().catch(() => '');
      let errMsg = `Error HTTP ${res.status}`;
      if (rawText.trimStart().startsWith('<') || res.status === 404) {
        errMsg = `Server API mengembalikan HTTP ${res.status} (belum aktif). Buka Pusat Kunci API untuk memasang kunci API pribadi atau periksa koneksi server.`;
      } else {
        try {
          const errJson = JSON.parse(rawText);
          errMsg = errJson.error || errJson.message || errMsg;
        } catch {
          if (rawText.trim()) errMsg = rawText.trim().slice(0, 260);
        }
      }
      throw new Error(errMsg);
    }

    const reader = res.body?.getReader();
    if (!reader) throw new Error('Stream respons tidak tersedia.');

    const decoder = new TextDecoder();
    let buffer = '';
    let accumulated = '';
    let collectedSources: WebSource[] = [];

    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      const lines = buffer.split('\n');
      buffer = lines.pop() || '';

      for (const line of lines) {
        const trimmed = line.trim();
        if (!trimmed.startsWith('data:')) continue;
        const dataStr = trimmed.slice(5).trim();
        if (!dataStr || dataStr === '[DONE]') continue;

        let parsed: any;
        try {
          parsed = JSON.parse(dataStr);
        } catch {
          continue;
        }
        if (parsed.error) throw new Error(parsed.error);
        if (Array.isArray(parsed.sources)) {
          collectedSources = parsed.sources;
        }
        if (parsed.text) {
          accumulated += parsed.text;
          onDelta(accumulated);
        }
      }
    }

    return { text: accumulated, sources: collectedSources };
  };

  const runSingleTargetWithFallback = async (
    primaryTarget: ModelTarget,
    historyMessages: ChatMessage[],
    effectiveSystem: string,
    signal: AbortSignal,
    onDelta: (acc: string) => void
  ): Promise<{ text: string; sources: WebSource[]; usedTarget: ModelTarget; fallbackFrom?: string }> => {
    try {
      const result = await streamSingleTarget(
        primaryTarget,
        historyMessages,
        effectiveSystem,
        signal,
        onDelta,
        useWebSearch
      );
      return { ...result, usedTarget: primaryTarget };
    } catch (err: any) {
      if (err?.name === 'AbortError' || !autoFallback) {
        throw err;
      }
      const fallbackProv = AI_PROVIDERS.find(
        (p) =>
          p.id !== 'custom' &&
          p.id !== primaryTarget.provider &&
          isProviderReady(p.id, apiKeys, hasServerGeminiKey)
      );
      if (!fallbackProv) throw err;
      const fallbackTarget: ModelTarget = {
        provider: fallbackProv.id,
        model: fallbackProv.models[0].id,
      };
      onDelta('');
      try {
        const fallbackRes = await streamSingleTarget(
          fallbackTarget,
          historyMessages,
          effectiveSystem,
          signal,
          onDelta,
          useWebSearch
        );
        return {
          ...fallbackRes,
          usedTarget: fallbackTarget,
          fallbackFrom:
            AI_PROVIDERS.find((p) => p.id === primaryTarget.provider)?.shortName ||
            primaryTarget.provider,
        };
      } catch {
        throw err;
      }
    }
  };

  const handleSendMessage = async (
    overridePrompt?: string,
    options?: { baseMessages?: ChatMessage[]; hiddenPromptLabel?: string }
  ) => {
    const rawText = (overridePrompt !== undefined ? overridePrompt : inputMessage).trim();
    const currentAtts = overridePrompt !== undefined ? [] : [...attachments];

    if ((!rawText && currentAtts.length === 0) || isGenerating) return;

    if (overridePrompt === undefined) {
      setInputMessage('');
      setAttachments([]);
    }
    setFileNotice(null);

    let userContent: string | MessagePart[];
    if (currentAtts.length > 0) {
      const parts: MessagePart[] = [];
      if (rawText) {
        parts.push({ type: 'text', text: rawText });
      } else {
        parts.push({ type: 'text', text: 'Analisis file berikut secara lengkap dan jelas.' });
      }
      currentAtts.forEach((att) => {
        parts.push({
          type: att.type,
          mime_type: att.mimeType,
          data: att.data,
          textContent: att.textContent,
          name: att.name,
          size: att.size,
        });
      });
      userContent = parts;
    } else {
      userContent = options?.hiddenPromptLabel || rawText;
    }

    const baseHistory = options?.baseMessages ?? currentSession.messages;
    const userMsg: ChatMessage = {
      id: `msg_${Date.now()}`,
      role: 'user',
      content: userContent,
      timestamp: Date.now(),
    };

    const nextMessages = [...baseHistory, userMsg];
    const requestMessages: ChatMessage[] = options?.hiddenPromptLabel
      ? [...baseHistory, { ...userMsg, content: rawText }]
      : nextMessages;

    const nextTitle =
      baseHistory.length === 0
        ? (options?.hiddenPromptLabel || rawText || currentAtts[0]?.name || 'Analisis File').slice(0, 38)
        : currentSession.title;

    updateCurrentSession((s) => ({
      ...s,
      title: nextTitle,
      messages: nextMessages,
      updatedAt: Date.now(),
    }));

    setIsGenerating(true);
    abortControllersRef.current = [];
    const effectiveSystem = buildEffectiveSystemInstruction(
      currentSession.systemInstruction,
      userProfile
    );

    const targets: ModelTarget[] =
      !options?.hiddenPromptLabel &&
      currentSession.parallelMode &&
      (currentSession.selectedTargets?.length || 0) > 0
        ? currentSession.selectedTargets!
        : [{ provider: currentSession.provider, model: currentSession.model }];

    if (targets.length === 1) {
      const target = targets[0];
      const controller = new AbortController();
      abortControllersRef.current = [controller];
      setStreamingText('');
      let latest = '';

      try {
        const res = await runSingleTargetWithFallback(
          target,
          requestMessages,
          effectiveSystem,
          controller.signal,
          (acc) => {
            latest = acc;
            setStreamingText(acc);
          }
        );

        const assistantMsg: ChatMessage = {
          id: `msg_${Date.now() + 1}`,
          role: 'assistant',
          content: res.text || 'Tidak ada respons yang dihasilkan.',
          provider: res.usedTarget.provider,
          model:
            res.usedTarget.provider === 'custom'
              ? apiKeys.customModel || res.usedTarget.model
              : res.usedTarget.model,
          sources: res.sources.length > 0 ? res.sources : undefined,
          fallbackFrom: res.fallbackFrom,
          timestamp: Date.now(),
        };
        updateCurrentSession((s) => ({
          ...s,
          messages: [...s.messages, assistantMsg],
          updatedAt: Date.now(),
        }));
        if (res.fallbackFrom) {
          const toName = AI_PROVIDERS.find((p) => p.id === res.usedTarget.provider)?.shortName || res.usedTarget.provider;
          showToast(`Dialihkan otomatis dari ${res.fallbackFrom} ke ${toName}.`);
        }
      } catch (err: any) {
        const assistantMsg: ChatMessage = {
          id: `msg_${Date.now() + 1}`,
          role: 'assistant',
          content:
            err?.name === 'AbortError'
              ? latest
                ? `${latest}\n\n*(Generasi dihentikan)*`
                : '*(Generasi dihentikan)*'
              : `**Gagal memproses permintaan:** ${err?.message || 'Periksa kunci API Anda di Pusat Kunci API.'}`,
          provider: target.provider,
          model: target.provider === 'custom' ? apiKeys.customModel || target.model : target.model,
          timestamp: Date.now(),
        };
        updateCurrentSession((s) => ({
          ...s,
          messages: [...s.messages, assistantMsg],
          updatedAt: Date.now(),
        }));
      } finally {
        setIsGenerating(false);
        setStreamingText('');
        abortControllersRef.current = [];
      }
    } else {
      // Parallel multi-AI mode
      const initialLive: ParallelReply[] = targets.map((t) => ({
        provider: t.provider,
        model: t.provider === 'custom' ? apiKeys.customModel || t.model : t.model,
        label: getModelDisplayName(t.provider, t.model, apiKeys.customModel),
        content: '',
        streaming: true,
      }));
      setParallelLiveReplies(initialLive);

      const finalReplies = [...initialLive];
      const tasks = targets.map(async (target, idx) => {
        const controller = new AbortController();
        abortControllersRef.current.push(controller);
        try {
          const res = await streamSingleTarget(
            target,
            requestMessages,
            effectiveSystem,
            controller.signal,
            (acc) => {
              finalReplies[idx] = { ...finalReplies[idx], content: acc, streaming: true };
              setParallelLiveReplies([...finalReplies]);
            },
            useWebSearch
          );
          finalReplies[idx] = {
            ...finalReplies[idx],
            content: res.text || 'Tidak ada respons.',
            sources: res.sources.length > 0 ? res.sources : undefined,
            streaming: false,
          };
        } catch (err: any) {
          finalReplies[idx] = {
            ...finalReplies[idx],
            streaming: false,
            error:
              err?.name === 'AbortError'
                ? 'Dihentikan oleh pengguna.'
                : err?.message || 'Kunci API belum aktif atau terjadi kesalahan.',
          };
        }
        setParallelLiveReplies([...finalReplies]);
      });

      await Promise.allSettled(tasks);

      const assistantMsg: ChatMessage = {
        id: `msg_${Date.now() + 1}`,
        role: 'assistant',
        content: '',
        timestamp: Date.now(),
        parallelReplies: finalReplies.map((r) => ({ ...r, streaming: false })),
      };
      updateCurrentSession((s) => ({
        ...s,
        messages: [...s.messages, assistantMsg],
        updatedAt: Date.now(),
      }));

      setIsGenerating(false);
      setParallelLiveReplies(null);
      abortControllersRef.current = [];
    }
  };

  const handleStopGenerating = () => {
    abortControllersRef.current.forEach((c) => c.abort());
  };

  const handleEditAndResend = (msg: ChatMessage) => {
    const idx = currentSession.messages.findIndex((m) => m.id === msg.id);
    if (idx === -1) return;
    const text =
      typeof msg.content === 'string'
        ? msg.content
        : msg.content
            .filter((p) => p.type === 'text' && p.text)
            .map((p) => p.text)
            .join('\n');
    updateCurrentSession((s) => ({
      ...s,
      messages: s.messages.slice(0, idx),
      updatedAt: Date.now(),
    }));
    setInputMessage(text);
    textareaRef.current?.focus();
    showToast('Pesan siap diedit dan dikirim ulang.');
  };

  const handleRegenerateReply = async (assistantMsgId: string) => {
    if (isGenerating) return;
    const idx = currentSession.messages.findIndex((m) => m.id === assistantMsgId);
    if (idx <= 0) return;
    const prevUser = currentSession.messages[idx - 1];
    if (prevUser.role !== 'user') return;
    const prevUserText =
      typeof prevUser.content === 'string'
        ? prevUser.content
        : prevUser.content
            .filter((p) => p.type === 'text' && p.text)
            .map((p) => p.text)
            .join('\n');
    const historyBefore = currentSession.messages.slice(0, idx - 1);
    await handleSendMessage(prevUserText, { baseMessages: historyBefore });
  };

  const handleSummarizeParallel = async (replies: ParallelReply[]) => {
    const valid = replies.filter((r) => r.content && !r.error);
    if (valid.length === 0 || isGenerating) return;
    const combined = valid
      .map((r, i) => `### Jawaban ${i + 1} (${r.label}):\n${r.content}`)
      .join('\n\n---\n\n');
    await handleSendMessage(
      `Bandingkan dan rangkum jawaban dari beberapa AI berikut dalam Bahasa Indonesia. Sebutkan: (1) Titik persamaan utama, (2) Perbedaan penting, dan (3) Kesimpulan / jawaban terbaik yang paling jelas:\n\n${combined}`,
      { hiddenPromptLabel: `Rangkum & bandingkan hasil dari ${valid.length} AI` }
    );
  };

  const handleQuickTranslate = async (text: string) => {
    if (!text.trim() || isGenerating) return;
    const looksIndonesian = /\b(dan|yang|untuk|dengan|adalah|tidak|bisa|dari|pada|ini|itu)\b/i.test(text);
    const targetLang = looksIndonesian ? 'Bahasa Inggris' : 'Bahasa Indonesia';
    await handleSendMessage(
      `Terjemahkan teks berikut ke ${targetLang} secara natural dan akurat tanpa tambahan komentar:\n\n${text}`,
      { hiddenPromptLabel: `Terjemahkan jawaban ke ${targetLang}` }
    );
  };

  const handleQuickSummarize = async (text: string) => {
    if (!text.trim() || isGenerating) return;
    await handleSendMessage(
      `Ringkas jawaban berikut menjadi poin-poin singkat yang mudah dipahami dalam Bahasa Indonesia:\n\n${text}`,
      { hiddenPromptLabel: 'Ringkas jawaban sebelumnya' }
    );
  };

  const handleToggleVoiceInput = () => {
    if (isListening) {
      try {
        recognitionRef.current?.stop();
      } catch {
        // ignore
      }
      setIsListening(false);
      return;
    }

    const SpeechRec =
      (window as any).SpeechRecognition || (window as any).webkitSpeechRecognition;
    if (!SpeechRec) {
      showToast('Browser Anda belum mendukung input suara. Gunakan Chrome atau Edge.');
      return;
    }

    const recognition = new SpeechRec();
    recognition.lang = 'id-ID';
    recognition.interimResults = true;
    recognition.continuous = true;

    const startingText = inputMessage.trim();
    recognition.onresult = (event: any) => {
      let transcript = '';
      for (let i = 0; i < event.results.length; i++) {
        transcript += event.results[i][0].transcript;
      }
      setInputMessage(startingText ? `${startingText} ${transcript}` : transcript);
    };
    recognition.onerror = () => {
      setIsListening(false);
      showToast('Mikrofon gagal menangkap suara.');
    };
    recognition.onend = () => {
      setIsListening(false);
    };

    recognitionRef.current = recognition;
    setIsListening(true);
    recognition.start();
  };

  const getMessagePlainText = (msg: ChatMessage): string => {
    if (msg.parallelReplies && msg.parallelReplies.length > 0) {
      return msg.parallelReplies
        .map((r) => `#### ${r.label}\n${r.content || r.error || ''}`)
        .join('\n\n');
    }
    if (typeof msg.content === 'string') return msg.content;
    return msg.content
      .map((p) => (p.type === 'text' ? p.text || '' : `[Lampiran: ${p.name || p.type}]`))
      .join('\n');
  };

  const triggerDownload = (content: string, filename: string, mime: string) => {
    const blob = new Blob([content], { type: mime });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  };

  const handleExportChat = () => {
    const safeName = currentSession.title.replace(/[^a-z0-9]/gi, '_').toLowerCase() || 'kumpulan_ai';
    triggerDownload(JSON.stringify(currentSession, null, 2), `${safeName}.json`, 'application/json');
    setShowExportMenu(false);
    showToast('Obrolan diekspor sebagai JSON.');
  };

  const handleExportMarkdown = () => {
    const lines = [`# ${currentSession.title}`, ''];
    currentSession.messages.forEach((m) => {
      const who = m.role === 'user' ? 'Anda' : getModelDisplayName(m.provider || currentSession.provider, m.model || '', apiKeys.customModel);
      lines.push(`### ${who}`);
      lines.push(getMessagePlainText(m));
      if (m.sources && m.sources.length > 0) {
        lines.push('', '**Sumber Web:**');
        m.sources.forEach((s) => lines.push(`- [${s.title || s.url}](${s.url})`));
      }
      lines.push('');
    });
    const safeName = currentSession.title.replace(/[^a-z0-9]/gi, '_').toLowerCase() || 'kumpulan_ai';
    triggerDownload(lines.join('\n'), `${safeName}.md`, 'text/markdown');
    setShowExportMenu(false);
    showToast('Obrolan diekspor sebagai Markdown.');
  };

  const handlePrintPdf = () => {
    setShowExportMenu(false);
    setTimeout(() => window.print(), 100);
  };

  const handleBackupAll = () => {
    const backup = {
      version: 1,
      exportedAt: new Date().toISOString(),
      sessions,
      userProfile,
    };
    triggerDownload(
      JSON.stringify(backup, null, 2),
      `kumpulan-ai-backup-${new Date().toISOString().slice(0, 10)}.json`,
      'application/json'
    );
    setShowExportMenu(false);
    showToast('Backup seluruh obrolan berhasil diunduh.');
  };

  const handleRestoreFile = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const parsed = JSON.parse(String(reader.result || '{}'));
        if (Array.isArray(parsed.sessions) && parsed.sessions.length > 0) {
          setSessions(parsed.sessions);
          setCurrentSessionId(parsed.sessions[0].id);
        }
        if (parsed.userProfile) {
          setUserProfile({ ...DEFAULT_USER_PROFILE, ...parsed.userProfile });
        }
        showToast('Backup berhasil dipulihkan!');
      } catch {
        showToast('File backup tidak valid.');
      }
    };
    reader.readAsText(file);
  };

  const handleCopyMessage = async (text: string, id: string) => {
    try {
      await navigator.clipboard.writeText(text);
      setCopiedMsgId(id);
      setTimeout(() => setCopiedMsgId(null), 1800);
    } catch {
      // ignore
    }
  };

  const renderUserContent = (content: string | MessagePart[]) => {
    if (typeof content === 'string') {
      return <p className="text-[14px] sm:text-[15px] leading-relaxed whitespace-pre-wrap">{content}</p>;
    }
    const textParts = content.filter((p) => p.type === 'text' && p.text);
    const mediaParts = content.filter((p) => p.type === 'image' && p.data);
    const fileParts = content.filter((p) => p.type !== 'text' && p.type !== 'image');

    return (
      <div className="space-y-2.5">
        {mediaParts.length > 0 && (
          <div className="flex flex-wrap gap-2">
            {mediaParts.map((part, idx) => (
              <figure key={idx} className="space-y-1">
                <img
                  src={`data:${part.mime_type || 'image/jpeg'};base64,${part.data}`}
                  alt={part.name || 'Foto terlampir'}
                  className="max-h-56 rounded-xl object-cover border border-white/20"
                />
                {part.name && (
                  <figcaption className="text-[11px] opacity-80 truncate max-w-[200px]">
                    {part.name}
                  </figcaption>
                )}
              </figure>
            ))}
          </div>
        )}

        {fileParts.length > 0 && (
          <div className="flex flex-wrap gap-2">
            {fileParts.map((part, idx) => (
              <div
                key={idx}
                className="flex items-center gap-2 px-3 py-2 rounded-xl bg-white/15 border border-white/20 text-xs"
              >
                <FileIcon mimeType={part.mime_type} name={part.name} className="w-4 h-4 shrink-0 text-white" />
                <span className="font-medium truncate max-w-[180px]">{part.name || 'File'}</span>
                {part.size ? (
                  <span className="opacity-75 tabular-nums shrink-0">{formatBytes(part.size)}</span>
                ) : null}
              </div>
            ))}
          </div>
        )}

        {textParts.map((part, idx) => (
          <p key={idx} className="text-[14px] sm:text-[15px] leading-relaxed whitespace-pre-wrap">
            {part.text}
          </p>
        ))}
      </div>
    );
  };

  const renderParallelGrid = (replies: ParallelReply[], msgKey: string) => {
    const colClass =
      replies.length === 3 ? 'lg:grid-cols-3 md:grid-cols-2' : 'md:grid-cols-2';
    return (
      <div className={`grid grid-cols-1 ${colClass} gap-3 w-full`}>
        {replies.map((reply, idx) => {
          const provName = AI_PROVIDERS.find((p) => p.id === reply.provider)?.shortName || reply.provider;
          return (
            <article
              key={`${msgKey}_${reply.provider}_${idx}`}
              className="flex flex-col p-4 rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0d1320] min-w-0"
            >
              <div className="flex items-center justify-between gap-2 pb-2.5 mb-2.5 border-b border-slate-200/80 dark:border-slate-800/80">
                <div className="min-w-0">
                  <div className="text-xs font-semibold font-display text-slate-900 dark:text-white truncate">
                    {reply.label}
                  </div>
                  <div className="text-[11px] text-slate-500 dark:text-slate-400">
                    {provName}
                    {reply.streaming ? ' · Menjawab...' : ''}
                  </div>
                </div>
                {reply.content && !reply.streaming && (
                  <button
                    type="button"
                    onClick={() => handleCopyMessage(reply.content, `${msgKey}_${idx}`)}
                    title="Salin jawaban"
                    className="p-1.5 rounded-lg text-slate-400 hover:text-slate-900 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors cursor-pointer shrink-0"
                  >
                    {copiedMsgId === `${msgKey}_${idx}` ? (
                      <Check className="w-3.5 h-3.5 text-emerald-500" />
                    ) : (
                      <Copy className="w-3.5 h-3.5" />
                    )}
                  </button>
                )}
              </div>

              {reply.error ? (
                <div className="flex items-start gap-2 text-xs text-rose-600 dark:text-rose-400 leading-relaxed">
                  <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{reply.error}</span>
                </div>
              ) : reply.content ? (
                <div className="space-y-3">
                  <MarkdownRenderer content={reply.content} />
                  {reply.sources && reply.sources.length > 0 && (
                    <div className="pt-2.5 border-t border-slate-200/80 dark:border-slate-800/80 space-y-1.5">
                      <div className="flex items-center gap-1.5 text-[11px] font-medium text-slate-500 dark:text-slate-400">
                        <Globe className="w-3 h-3 text-sky-600 dark:text-sky-400" />
                        <span>Sumber Web</span>
                      </div>
                      <div className="flex flex-wrap gap-x-3 gap-y-1">
                        {reply.sources.map((src, sIdx) => (
                          <a
                            key={`${msgKey}_${idx}_src_${sIdx}`}
                            href={src.url}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="inline-flex items-center gap-1 text-[11px] text-sky-600 dark:text-sky-400 hover:underline max-w-[220px] truncate"
                          >
                            <span className="truncate">{src.title || src.url.replace(/^https?:\/\//, '')}</span>
                            <ExternalLink className="w-2.5 h-2.5 shrink-0" />
                          </a>
                        ))}
                      </div>
                    </div>
                  )}
                </div>
              ) : (
                <p className="text-xs text-slate-400">Menunggu respons...</p>
              )}
            </article>
          );
        })}
      </div>
    );
  };

  const filteredSessions = useMemo(() => {
    const q = searchTerm.toLowerCase();
    return sessions.filter((s) => {
      const matchesSearch = !q || s.title.toLowerCase().includes(q);
      const matchesFolder = folderFilter === 'all' || (s.folder || 'umum') === folderFilter;
      return matchesSearch && matchesFolder;
    });
  }, [sessions, searchTerm, folderFilter]);

  const estimatedPromptTokens = useMemo(
    () => estimateTokens(inputMessage, attachments),
    [inputMessage, attachments]
  );

  const activeProviderConfig = useMemo(
    () => AI_PROVIDERS.find((p) => p.id === currentSession.provider),
    [currentSession.provider]
  );
  const activeProviderName = activeProviderConfig?.shortName || 'AI';
  const activeModelName = getModelDisplayName(
    currentSession.provider,
    currentSession.model,
    apiKeys.customModel
  );
  const parallelTargetsCount = currentSession.selectedTargets?.length || 0;
  const activeProviderReady = isProviderReady(
    currentSession.provider,
    apiKeys,
    hasServerGeminiKey
  );
  const missingParallelTargets = useMemo(
    () =>
      (currentSession.selectedTargets || []).filter(
        (t) => !isProviderReady(t.provider, apiKeys, hasServerGeminiKey)
      ),
    [currentSession.selectedTargets, apiKeys, hasServerGeminiKey]
  );
  const readyProviders = useMemo(
    () => AI_PROVIDERS.filter((p) => isProviderReady(p.id, apiKeys, hasServerGeminiKey)),
    [apiKeys, hasServerGeminiKey]
  );

  return (
    <div className="flex h-screen w-screen overflow-hidden print:h-auto print:overflow-visible bg-[#f3f6fb] dark:bg-[#05080f] text-slate-900 dark:text-slate-100">
      {/* Mobile Sidebar Backdrop */}
      {sidebarOpen && (
        <div
          className="fixed inset-0 bg-slate-950/50 backdrop-blur-[2px] z-30 lg:hidden print:hidden"
          onClick={() => setSidebarOpen(false)}
          aria-hidden="true"
        />
      )}

      {/* SIDEBAR */}
      <aside
        className={`${
          sidebarOpen ? 'translate-x-0 w-[272px]' : '-translate-x-full lg:w-0 lg:overflow-hidden lg:border-r-0'
        } fixed lg:relative inset-y-0 left-0 z-40 flex flex-col print:hidden border-r border-slate-200 dark:border-slate-800/80 bg-white dark:bg-[#090d16] transition-all duration-200 shrink-0`}
      >
        {/* Brand Row */}
        <div className="h-14 px-4 flex items-center justify-between border-b border-slate-200/80 dark:border-slate-800/70 shrink-0">
          <button
            type="button"
            onClick={handleCreateNewChat}
            className="flex items-center gap-2.5 whitespace-nowrap shrink-0 cursor-pointer"
          >
            <BrandMark />
            <span className="font-display font-semibold text-base tracking-tight text-slate-900 dark:text-white">
              Kumpulan AI
            </span>
          </button>
          <button
            type="button"
            onClick={() => setSidebarOpen(false)}
            aria-label="Tutup panel samping"
            className="p-1.5 rounded-lg text-slate-500 hover:text-slate-900 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Studio Navigation */}
        <div className="p-3 space-y-2 shrink-0">
          <button
            type="button"
            onClick={() => {
              setActiveView('chat');
              handleCreateNewChat();
            }}
            className="w-full flex items-center justify-center gap-2 py-2.5 px-4 rounded-xl bg-sky-600 hover:bg-sky-500 text-white text-sm font-medium transition-colors cursor-pointer whitespace-nowrap"
          >
            <Plus className="w-4 h-4" />
            <span>Obrolan Baru</span>
          </button>

          <nav className="grid grid-cols-4 gap-1 p-1 rounded-xl bg-slate-100 dark:bg-slate-950" aria-label="Ruang kerja">
            {(
              [
                { id: 'chat', label: 'Chat', Icon: MessageSquare },
                { id: 'image', label: 'Gambar', Icon: ImageIcon },
                { id: 'voice', label: 'Suara', Icon: Volume2 },
                { id: 'animation', label: 'Animasi', Icon: Film },
              ] as const
            ).map(({ id, label, Icon }) => {
              const active = activeView === id;
              return (
                <button
                  key={id}
                  type="button"
                  onClick={() => {
                    setActiveView(id);
                    if (window.innerWidth < 1024) setSidebarOpen(false);
                  }}
                  className={`flex flex-col items-center justify-center gap-0.5 py-1.5 px-1 rounded-lg text-[11px] font-medium transition-all cursor-pointer whitespace-nowrap ${
                    active
                      ? 'bg-white dark:bg-slate-800 text-sky-700 dark:text-sky-300 shadow-sm'
                      : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                  }`}
                >
                  <Icon className="w-3.5 h-3.5 shrink-0" />
                  <span>{label}</span>
                </button>
              );
            })}
          </nav>

          {/* Quick Command Palette Trigger */}
          <button
            type="button"
            onClick={() => setShowCommandPalette(true)}
            className="w-full flex items-center justify-between gap-2 px-3 py-1.5 rounded-xl border border-slate-200 dark:border-slate-800 bg-slate-50/80 dark:bg-slate-950/70 text-xs text-slate-500 dark:text-slate-400 hover:border-sky-500/50 transition-colors cursor-pointer"
          >
            <span className="flex items-center gap-1.5">
              <Command className="w-3 h-3" />
              <span>Aksi cepat...</span>
            </span>
            <span className="font-mono text-[10px]">Ctrl+K</span>
          </button>
        </div>

        {/* Search & Folder Filter */}
        <div className="px-3 pb-2 space-y-2 shrink-0">
          <div className="flex items-center gap-2 px-3 py-1.5 rounded-xl border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-950/70">
            <Search className="w-3.5 h-3.5 text-slate-400 shrink-0" />
            <input
              type="text"
              value={searchTerm}
              onChange={(e) => setSearchTerm(e.target.value)}
              placeholder="Cari riwayat..."
              className="w-full bg-transparent text-xs outline-none placeholder:text-slate-400 dark:placeholder:text-slate-500"
            />
          </div>

          <div className="flex items-center gap-1 overflow-x-auto pb-0.5">
            <button
              type="button"
              onClick={() => setFolderFilter('all')}
              className={`px-2 py-0.5 rounded-md text-[11px] font-medium whitespace-nowrap cursor-pointer transition-colors ${
                folderFilter === 'all'
                  ? 'bg-sky-500/15 text-sky-700 dark:text-sky-300'
                  : 'text-slate-500 hover:text-slate-900 dark:hover:text-slate-200'
              }`}
            >
              Semua
            </button>
            {CHAT_FOLDERS.map((f) => (
              <button
                key={f.id}
                type="button"
                onClick={() => setFolderFilter(f.id)}
                className={`px-2 py-0.5 rounded-md text-[11px] font-medium whitespace-nowrap cursor-pointer transition-colors ${
                  folderFilter === f.id
                    ? 'bg-sky-500/15 text-sky-700 dark:text-sky-300'
                    : 'text-slate-500 hover:text-slate-900 dark:hover:text-slate-200'
                }`}
              >
                {f.label}
              </button>
            ))}
          </div>
        </div>

        {/* Sessions List */}
        <div className="flex-1 overflow-y-auto px-3 py-2 space-y-1">
          <p className="px-2.5 pb-1 text-[11px] font-medium text-slate-400 dark:text-slate-500">
            Riwayat Obrolan
          </p>
          {filteredSessions.length === 0 ? (
            <p className="text-xs text-slate-400 px-3 py-4 text-center">
              Belum ada obrolan di folder ini.
            </p>
          ) : (
            filteredSessions.map((session) => {
              const isActive = session.id === currentSession.id;
              const provLabel = session.parallelMode
                ? `${session.selectedTargets?.length || 2} AI paralel`
                : AI_PROVIDERS.find((p) => p.id === session.provider)?.shortName || 'AI';
              return (
                <div
                  key={session.id}
                  onClick={() => {
                    setActiveView('chat');
                    setCurrentSessionId(session.id);
                    if (window.innerWidth < 1024) setSidebarOpen(false);
                  }}
                  className={`group flex items-center justify-between gap-2 px-3 py-2.5 rounded-xl cursor-pointer transition-colors ${
                    isActive
                      ? 'bg-sky-50 dark:bg-slate-800/80 text-slate-950 dark:text-white'
                      : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-900/70 hover:text-slate-900 dark:hover:text-slate-200'
                  }`}
                >
                  <div className="flex items-center gap-2.5 min-w-0">
                    <MessageSquare className="w-3.5 h-3.5 shrink-0 opacity-60" />
                    <div className="min-w-0">
                      <p className="text-xs font-medium truncate">{session.title}</p>
                      <p className="text-[11px] opacity-60 truncate tabular-nums">
                        {provLabel} · {session.messages.length} pesan
                      </p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={(e) => handleDeleteSession(session.id, e)}
                    aria-label="Hapus obrolan"
                    className="opacity-0 group-hover:opacity-100 focus:opacity-100 p-1 rounded-md text-slate-400 hover:text-rose-500 hover:bg-rose-500/10 transition-all cursor-pointer shrink-0"
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                </div>
              );
            })
          )}
        </div>

        {/* Sidebar Footer */}
        <div className="p-3 border-t border-slate-200/80 dark:border-slate-800/70 space-y-1 shrink-0">
          <div className="pb-1">
            <PWAInstallButton variant="sidebar" />
          </div>
          <button
            type="button"
            onClick={() => openApiKeysModal()}
            className="w-full flex items-center justify-between gap-2 px-3 py-2.5 rounded-xl text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800/70 transition-colors cursor-pointer whitespace-nowrap"
          >
            <span className="flex items-center gap-2.5">
              <KeyRound className="w-4 h-4 text-sky-600 dark:text-sky-400" />
              <span>Pusat Kunci API</span>
            </span>
            <span className="text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
              {readyProviderCount}/{AI_PROVIDERS.length} siap
            </span>
          </button>

          <button
            type="button"
            onClick={() => setShowQuickGuide(true)}
            className="w-full flex items-center gap-2.5 px-3 py-2.5 rounded-xl text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800/70 transition-colors cursor-pointer whitespace-nowrap"
          >
            <HelpCircle className="w-4 h-4 text-sky-600 dark:text-sky-400" />
            <span>Panduan Cepat</span>
          </button>

          <button
            type="button"
            onClick={() => setDarkMode((prev) => !prev)}
            className="w-full flex items-center gap-2.5 px-3 py-2.5 rounded-xl text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800/70 transition-colors cursor-pointer whitespace-nowrap"
          >
            {darkMode ? (
              <>
                <Sun className="w-4 h-4 text-amber-400" />
                <span>Mode Terang</span>
              </>
            ) : (
              <>
                <Moon className="w-4 h-4 text-sky-700" />
                <span>Mode Gelap</span>
              </>
            )}
          </button>
        </div>
      </aside>

      {/* MAIN WORKSPACE */}
      <main
        className="flex-1 flex flex-col min-w-0 h-full print:h-auto relative bg-futuristic"
        onDragEnter={handleDragEnter}
        onDragLeave={handleDragLeave}
        onDragOver={handleDragOver}
        onDrop={handleDrop}
      >
        {/* Drag-and-Drop Overlay */}
        {isDragging && (
          <div className="fixed lg:absolute inset-0 z-40 flex items-center justify-center bg-sky-950/75 backdrop-blur-sm p-6 pointer-events-none">
            <div className="max-w-md w-full p-8 rounded-2xl border-2 border-dashed border-sky-400 bg-slate-950/80 text-center space-y-2 text-white">
              <Upload className="w-10 h-10 text-sky-400 mx-auto" />
              <h3 className="text-lg font-semibold font-display">Lepaskan file untuk dianalisis</h3>
              <p className="text-xs text-slate-300">
                Mendukung foto, PDF, dokumen teks, CSV, JSON, kode program, audio, dan video (maks. 15 MB).
              </p>
            </div>
          </div>
        )}

        {/* Top Header */}
        <header className="h-14 px-4 sm:px-6 border-b border-slate-200/80 dark:border-slate-800/80 bg-white/80 dark:bg-[#070a10]/80 backdrop-blur-md flex items-center justify-between gap-4 shrink-0 z-20 print:hidden">
          {/* Left: Menu trigger + Active AI selector */}
          <div className="flex items-center gap-2.5 min-w-0">
            {!sidebarOpen && (
              <button
                type="button"
                onClick={() => setSidebarOpen(true)}
                aria-label="Buka panel samping"
                className="p-2 rounded-xl border border-slate-200 dark:border-slate-800 hover:bg-slate-100 dark:hover:bg-slate-900 transition-colors cursor-pointer shrink-0"
              >
                <Menu className="w-4 h-4" />
              </button>
            )}

            {activeView === 'chat' ? (
              <button
                type="button"
                onClick={() => setShowModelModal(true)}
                className="flex items-center gap-2 px-3 py-1.5 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0d1320] hover:border-sky-500/60 transition-colors cursor-pointer min-w-0"
              >
                {currentSession.parallelMode ? (
                  <Layers className="w-4 h-4 text-sky-600 dark:text-sky-400 shrink-0" />
                ) : null}
                <span className="text-xs sm:text-sm font-medium truncate whitespace-nowrap">
                  {currentSession.parallelMode
                    ? `Mode Paralel (${parallelTargetsCount} AI)`
                    : `${activeModelName}`}
                </span>
                {!currentSession.parallelMode && (
                  <span className="hidden sm:inline text-xs text-slate-400 whitespace-nowrap">
                    · {activeProviderName}
                  </span>
                )}
                <ChevronDown className="w-3.5 h-3.5 text-slate-400 shrink-0" />
              </button>
            ) : (
              <span className="text-sm font-semibold font-display text-slate-900 dark:text-white whitespace-nowrap truncate">
                {activeView === 'image'
                  ? 'Studio Gambar AI'
                  : activeView === 'voice'
                  ? 'Studio Suara AI'
                  : 'Studio Animasi & Video'}
              </span>
            )}
          </div>

          {/* Right: Concise functional actions */}
          <div className="flex items-center gap-1.5 sm:gap-2 shrink-0">
            {activeView === 'chat' && (
              <>
                <select
                  aria-label="Folder obrolan"
                  value={currentSession.folder || 'umum'}
                  onChange={(e) =>
                    updateCurrentSession((s) => ({
                      ...s,
                      folder: e.target.value as ChatFolderId,
                    }))
                  }
                  className="hidden lg:block px-2 py-1.5 rounded-xl text-xs font-medium border border-slate-200 dark:border-slate-800 bg-transparent text-slate-700 dark:text-slate-300 outline-none focus:border-sky-500 cursor-pointer"
                >
                  {CHAT_FOLDERS.map((f) => (
                    <option key={f.id} value={f.id} className="bg-white dark:bg-slate-900">
                      {f.label}
                    </option>
                  ))}
                </select>

                <button
                  type="button"
                  onClick={() => openSystemModal('session')}
                  title="Instruksi & Profil Memori"
                  className="inline-flex items-center gap-1.5 px-2.5 sm:px-3 py-1.5 rounded-xl text-xs font-medium border border-slate-200 dark:border-slate-800 hover:bg-slate-100 dark:hover:bg-slate-900 text-slate-700 dark:text-slate-300 transition-colors cursor-pointer whitespace-nowrap shrink-0"
                >
                  <SlidersHorizontal className="w-3.5 h-3.5" />
                  <span className="hidden md:inline">Instruksi</span>
                </button>

                <div className="relative">
                  <button
                    type="button"
                    onClick={() => setShowExportMenu((prev) => !prev)}
                    title="Ekspor & Backup"
                    className="inline-flex items-center gap-1.5 px-2.5 sm:px-3 py-1.5 rounded-xl text-xs font-medium border border-slate-200 dark:border-slate-800 hover:bg-slate-100 dark:hover:bg-slate-900 text-slate-700 dark:text-slate-300 transition-colors cursor-pointer whitespace-nowrap shrink-0"
                  >
                    <Download className="w-3.5 h-3.5" />
                    <span className="hidden md:inline">Ekspor</span>
                  </button>

                  {showExportMenu && (
                    <>
                      <div
                        className="fixed inset-0 z-30"
                        onClick={() => setShowExportMenu(false)}
                        aria-hidden="true"
                      />
                      <div className="absolute right-0 mt-2 w-52 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0b101c] shadow-xl py-1.5 z-40 text-xs">
                        <button
                          type="button"
                          onClick={handleExportMarkdown}
                          className="w-full text-left px-3.5 py-2 hover:bg-sky-500/10 cursor-pointer"
                        >
                          Ekspor Markdown (.md)
                        </button>
                        <button
                          type="button"
                          onClick={handlePrintPdf}
                          className="w-full text-left px-3.5 py-2 hover:bg-sky-500/10 cursor-pointer"
                        >
                          Cetak / Simpan PDF
                        </button>
                        <button
                          type="button"
                          onClick={handleExportChat}
                          className="w-full text-left px-3.5 py-2 hover:bg-sky-500/10 cursor-pointer"
                        >
                          Ekspor Sesi (JSON)
                        </button>
                        <div className="my-1 border-t border-slate-200 dark:border-slate-800" />
                        <button
                          type="button"
                          onClick={handleBackupAll}
                          className="w-full text-left px-3.5 py-2 hover:bg-sky-500/10 cursor-pointer"
                        >
                          Backup Semua Obrolan
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            setShowExportMenu(false);
                            restoreInputRef.current?.click();
                          }}
                          className="w-full text-left px-3.5 py-2 hover:bg-sky-500/10 cursor-pointer"
                        >
                          Pulihkan dari Backup
                        </button>
                      </div>
                    </>
                  )}
                </div>
                <input
                  ref={restoreInputRef}
                  type="file"
                  accept="application/json"
                  onChange={handleRestoreFile}
                  className="hidden"
                />
              </>
            )}

            <button
              type="button"
              onClick={() => openApiKeysModal()}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl text-xs font-medium bg-sky-600 hover:bg-sky-500 text-white transition-colors cursor-pointer whitespace-nowrap shrink-0"
            >
              <KeyRound className="w-3.5 h-3.5" />
              <span>Kunci API</span>
            </button>
          </div>
        </header>

        {/* Transient status toast */}
        {statusToast && (
          <div className="fixed bottom-24 right-5 z-50 px-4 py-2.5 rounded-xl bg-slate-900 dark:bg-sky-600 text-white text-xs font-medium shadow-lg animate-rise">
            {statusToast}
          </div>
        )}

        {activeView === 'image' ? (
          <Suspense
            fallback={
              <div className="flex-1 flex items-center justify-center text-xs text-slate-500 dark:text-slate-400">
                Memuat Studio Gambar...
              </div>
            }
          >
            <ImageStudio
              apiKeys={apiKeys}
              onOpenApiKeys={(q) => openApiKeysModal(q)}
              onSendImageToChat={(base64, mimeType, prompt) => {
                setAttachments((prev) => [
                  ...prev,
                  {
                    id: `att_img_${Date.now()}`,
                    name: 'gambar-ai.png',
                    type: 'image',
                    mimeType,
                    data: base64,
                    size: Math.round((base64.length * 3) / 4),
                  },
                ]);
                setInputMessage(`Analisis gambar yang baru saya buat ini: "${prompt}"`);
                setActiveView('chat');
              }}
            />
          </Suspense>
        ) : activeView === 'voice' ? (
          <Suspense
            fallback={
              <div className="flex-1 flex items-center justify-center text-xs text-slate-500 dark:text-slate-400">
                Memuat Studio Suara...
              </div>
            }
          >
            <VoiceStudio
              apiKeys={apiKeys}
              onOpenApiKeys={() => openApiKeysModal()}
              initialText={voiceDraftScript}
            />
          </Suspense>
        ) : activeView === 'animation' ? (
          <Suspense
            fallback={
              <div className="flex-1 flex items-center justify-center text-xs text-slate-500 dark:text-slate-400">
                Memuat Studio Animasi...
              </div>
            }
          >
            <AnimationStudio
              apiKeys={apiKeys}
              onOpenApiKeys={() => openApiKeysModal()}
              onSendScriptToVoice={(script) => {
                setVoiceDraftScript(script);
                setActiveView('voice');
              }}
            />
          </Suspense>
        ) : (
        <>
        {/* Chat Messages Area */}
        <div className="flex-1 overflow-y-auto print:overflow-visible px-4 sm:px-6 py-6">
          <div className="max-w-4xl mx-auto space-y-6">
            {currentSession.messages.length === 0 ? (
              <div className="min-h-[60vh] flex flex-col items-center justify-center text-center py-6 sm:py-10 space-y-7 animate-rise">
                {/* Focused Hero */}
                <div className="flex flex-col items-center space-y-3 max-w-2xl">
                  <BrandMark />
                  <h1 className="text-3xl sm:text-4xl lg:text-[42px] leading-[1.12] font-semibold font-display tracking-tight text-balance text-slate-950 dark:text-white">
                    Satu ruang untuk semua AI Anda
                  </h1>
                  <p className="text-sm sm:text-base text-slate-600 dark:text-slate-400 leading-relaxed max-w-xl">
                    Tanya AI, analisis foto dan dokumen, buat animasi, atau ubah teks menjadi suara alami — semuanya dalam satu antarmuka yang bersih.
                  </p>
                </div>

                {/* 3-Step Friendly Quick Start */}
                <div className="w-full max-w-2xl grid grid-cols-1 sm:grid-cols-3 border-y border-slate-200/90 dark:border-slate-800/80 divide-y sm:divide-y-0 sm:divide-x divide-slate-200/90 dark:divide-slate-800/80 text-left">
                  <button
                    type="button"
                    onClick={() => setShowModelModal(true)}
                    className="py-3 sm:px-4 first:sm:pl-0 hover:bg-sky-500/5 transition-colors cursor-pointer"
                  >
                    <div className="text-[11px] font-mono text-sky-600 dark:text-sky-400 tabular-nums">
                      01. Pilih AI
                    </div>
                    <div className="text-xs font-medium text-slate-900 dark:text-white mt-0.5 tabular-nums">
                      {readyProviderCount} dari {AI_PROVIDERS.length} siap dipakai
                    </div>
                  </button>

                  <button
                    type="button"
                    onClick={() => openApiKeysModal()}
                    className="py-3 sm:px-4 hover:bg-sky-500/5 transition-colors cursor-pointer"
                  >
                    <div className="text-[11px] font-mono text-sky-600 dark:text-sky-400 tabular-nums">
                      02. Tambah Kunci Gratis
                    </div>
                    <div className="text-xs font-medium text-slate-900 dark:text-white mt-0.5">
                      Opsional · Tempel &amp; tes koneksi
                    </div>
                  </button>

                  <button
                    type="button"
                    onClick={() => textareaRef.current?.focus()}
                    className="py-3 sm:px-4 last:sm:pr-0 hover:bg-sky-500/5 transition-colors cursor-pointer"
                  >
                    <div className="text-[11px] font-mono text-sky-600 dark:text-sky-400 tabular-nums">
                      03. Mulai Ngobrol
                    </div>
                    <div className="text-xs font-medium text-slate-900 dark:text-white mt-0.5">
                      Ketik pesan atau seret file ke sini
                    </div>
                  </button>
                </div>

                {/* Primary Workspace Actions */}
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 w-full max-w-2xl text-left">
                  <button
                    type="button"
                    onClick={() => fileInputRef.current?.click()}
                    className="card-horizon p-4 rounded-2xl border border-slate-200 dark:border-slate-800 panel-surface hover:border-sky-500/60 transition-colors cursor-pointer space-y-1.5"
                  >
                    <div className="flex items-center gap-2 text-sm font-semibold font-display text-slate-900 dark:text-white">
                      <Upload className="w-4 h-4 text-sky-600 dark:text-sky-400 shrink-0" />
                      <span>Analisis Dokumen &amp; Kode</span>
                    </div>
                    <p className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
                      Ringkas atau tanya isi PDF, CSV, JSON, dokumen teks, kode, audio, atau video.
                    </p>
                  </button>

                  <button
                    type="button"
                    onClick={() => imageInputRef.current?.click()}
                    className="card-horizon p-4 rounded-2xl border border-slate-200 dark:border-slate-800 panel-surface hover:border-sky-500/60 transition-colors cursor-pointer space-y-1.5"
                  >
                    <div className="flex items-center gap-2 text-sm font-semibold font-display text-slate-900 dark:text-white">
                      <ImageIcon className="w-4 h-4 text-sky-600 dark:text-sky-400 shrink-0" />
                      <span>Baca Foto &amp; Screenshot</span>
                    </div>
                    <p className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
                      Ekstrak teks dari gambar, jelaskan diagram, atau periksa tampilan desain UI.
                    </p>
                  </button>

                  <button
                    type="button"
                    onClick={() => setActiveView('animation')}
                    className="card-horizon p-4 rounded-2xl border border-slate-200 dark:border-slate-800 panel-surface hover:border-sky-500/60 transition-colors cursor-pointer space-y-1.5"
                  >
                    <div className="flex items-center gap-2 text-sm font-semibold font-display text-slate-900 dark:text-white">
                      <Film className="w-4 h-4 text-sky-600 dark:text-sky-400 shrink-0" />
                      <span>Studio Animasi &amp; Video</span>
                    </div>
                    <p className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
                      Buat animasi 60fps instan (.WEBM / .HTML) atau video AI open-source gratis.
                    </p>
                  </button>

                  <button
                    type="button"
                    onClick={() => setActiveView('voice')}
                    className="card-horizon p-4 rounded-2xl border border-slate-200 dark:border-slate-800 panel-surface hover:border-sky-500/60 transition-colors cursor-pointer space-y-1.5"
                  >
                    <div className="flex items-center gap-2 text-sm font-semibold font-display text-slate-900 dark:text-white">
                      <Volume2 className="w-4 h-4 text-sky-600 dark:text-sky-400 shrink-0" />
                      <span>Studio Suara AI (TTS)</span>
                    </div>
                    <p className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
                      Ubah teks jadi suara alami, dialog podcast 2 suara, atau mode offline.
                    </p>
                  </button>
                </div>

                {/* Quick Switch Ready AIs */}
                <div className="flex flex-wrap items-center justify-center gap-2 max-w-2xl text-xs">
                  <span className="text-slate-500 dark:text-slate-400">Siap dipakai:</span>
                  {readyProviders.slice(0, 4).map((prov) => {
                    const isCurrent =
                      !currentSession.parallelMode && currentSession.provider === prov.id;
                    return (
                      <button
                        key={prov.id}
                        type="button"
                        onClick={() =>
                          updateCurrentSession((s) => ({
                            ...s,
                            provider: prov.id,
                            model: prov.models[0].id,
                            parallelMode: false,
                          }))
                        }
                        className={`px-3 py-1 rounded-lg border transition-colors cursor-pointer whitespace-nowrap ${
                          isCurrent
                            ? 'border-sky-500 bg-sky-500/10 text-sky-700 dark:text-sky-300 font-medium'
                            : 'border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-300 hover:border-sky-500/50'
                        }`}
                      >
                        {prov.shortName}
                      </button>
                    );
                  })}
                  <button
                    type="button"
                    onClick={() => openModelPicker('open')}
                    className="px-3 py-1 rounded-lg border border-slate-200 dark:border-slate-800 text-slate-700 dark:text-slate-200 hover:border-sky-500/60 hover:text-sky-600 dark:hover:text-sky-300 transition-colors cursor-pointer whitespace-nowrap"
                  >
                    Mode Terbuka (Uncensored)
                  </button>
                  <button
                    type="button"
                    onClick={() => openModelPicker('all')}
                    className="px-2.5 py-1 text-sky-600 dark:text-sky-400 hover:underline font-medium cursor-pointer whitespace-nowrap"
                  >
                    Lihat semua {AI_PROVIDERS.length} AI →
                  </button>
                </div>

                {/* Quick Example Prompts */}
                <div className="flex flex-wrap items-center justify-center gap-2 max-w-2xl">
                  {[
                    'Buat ringkasan cepat dari dokumen yang saya kirim',
                    'Jelaskan perbedaan React dan Next.js secara ringkas',
                    'Bantu perbaiki bug di kode TypeScript',
                  ].map((prompt) => (
                    <button
                      key={prompt}
                      type="button"
                      onClick={() => handleSendMessage(prompt)}
                      className="px-3.5 py-2 rounded-xl text-xs border border-slate-200 dark:border-slate-800 bg-white/75 dark:bg-slate-900/50 text-slate-700 dark:text-slate-300 hover:border-sky-500/60 hover:text-sky-600 dark:hover:text-sky-300 transition-colors cursor-pointer"
                    >
                      {prompt}
                    </button>
                  ))}
                </div>
              </div>
            ) : (
              currentSession.messages.map((msg) => {
                if (msg.role === 'user') {
                  return (
                    <div key={msg.id} className="group flex flex-col items-end gap-1">
                      <div className="max-w-[88%] sm:max-w-[78%] px-4 py-3 rounded-2xl rounded-br-sm bg-sky-600 text-white">
                        {renderUserContent(msg.content)}
                      </div>
                      <div className="flex items-center gap-2 text-[11px] text-slate-400 tabular-nums px-1">
                        <button
                          type="button"
                          onClick={() => handleEditAndResend(msg)}
                          className="opacity-0 group-hover:opacity-100 focus:opacity-100 inline-flex items-center gap-1 hover:text-sky-600 dark:hover:text-sky-400 transition-all cursor-pointer"
                        >
                          <Pencil className="w-3 h-3" />
                          <span>Edit</span>
                        </button>
                        <span>
                          {new Date(msg.timestamp).toLocaleTimeString('id-ID', {
                            hour: '2-digit',
                            minute: '2-digit',
                          })}
                        </span>
                      </div>
                    </div>
                  );
                }

                if (msg.parallelReplies && msg.parallelReplies.length > 0) {
                  const hasMultipleValid =
                    msg.parallelReplies.filter((r) => r.content && !r.error).length >= 2;
                  return (
                    <div key={msg.id} className="space-y-1.5">
                      {renderParallelGrid(msg.parallelReplies, msg.id)}
                      <div className="flex flex-wrap items-center justify-between gap-2 px-1">
                        <span className="text-[11px] text-slate-400 tabular-nums">
                          Perbandingan {msg.parallelReplies.length} AI ·{' '}
                          {new Date(msg.timestamp).toLocaleTimeString('id-ID', {
                            hour: '2-digit',
                            minute: '2-digit',
                          })}
                        </span>
                        {hasMultipleValid && (
                          <button
                            type="button"
                            disabled={isGenerating}
                            onClick={() => handleSummarizeParallel(msg.parallelReplies!)}
                            className="text-xs font-medium text-sky-600 dark:text-sky-400 hover:underline disabled:opacity-50 cursor-pointer"
                          >
                            Rangkum &amp; Bandingkan Otomatis →
                          </button>
                        )}
                      </div>
                    </div>
                  );
                }

                const replyModelLabel = msg.provider
                  ? getModelDisplayName(msg.provider, msg.model || '', apiKeys.customModel)
                  : 'Kumpulan AI';
                const replyText = typeof msg.content === 'string' ? msg.content : '';

                return (
                  <div key={msg.id} className="flex flex-col items-start gap-1.5">
                    <div className="max-w-full sm:max-w-[90%] w-full sm:w-auto px-4 sm:px-5 py-3.5 rounded-2xl rounded-bl-sm border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0d1320] text-slate-900 dark:text-slate-100 space-y-3">
                      <MarkdownRenderer content={replyText} />

                      {msg.sources && msg.sources.length > 0 && (
                        <div className="pt-2.5 border-t border-slate-200/80 dark:border-slate-800/80 space-y-1.5">
                          <div className="flex items-center gap-1.5 text-[11px] font-medium text-slate-500 dark:text-slate-400">
                            <Globe className="w-3 h-3 text-sky-600 dark:text-sky-400" />
                            <span>Sumber Pencarian Web</span>
                          </div>
                          <div className="flex flex-wrap gap-x-3 gap-y-1">
                            {msg.sources.map((src, sIdx) => (
                              <a
                                key={`${msg.id}_src_${sIdx}`}
                                href={src.url}
                                target="_blank"
                                rel="noopener noreferrer"
                                className="inline-flex items-center gap-1 text-[11px] text-sky-600 dark:text-sky-400 hover:underline max-w-[260px] truncate"
                              >
                                <span className="truncate">{src.title || src.url.replace(/^https?:\/\//, '')}</span>
                                <ExternalLink className="w-2.5 h-2.5 shrink-0" />
                              </a>
                            ))}
                          </div>
                        </div>
                      )}
                    </div>

                    <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1 text-[11px] text-slate-400 px-1 tabular-nums">
                      <span>{replyModelLabel}</span>
                      {msg.fallbackFrom && (
                        <span className="text-amber-600 dark:text-amber-400">
                          · Cadangan dari {msg.fallbackFrom}
                        </span>
                      )}
                      <span aria-hidden="true">·</span>
                      <span>
                        {new Date(msg.timestamp).toLocaleTimeString('id-ID', {
                          hour: '2-digit',
                          minute: '2-digit',
                        })}
                      </span>
                      {replyText && (
                        <>
                          <span aria-hidden="true">·</span>
                          <button
                            type="button"
                            onClick={() => handleCopyMessage(replyText, msg.id)}
                            className="inline-flex items-center gap-1 hover:text-slate-700 dark:hover:text-slate-200 transition-colors cursor-pointer"
                          >
                            {copiedMsgId === msg.id ? (
                              <>
                                <Check className="w-3 h-3 text-emerald-500" />
                                <span className="text-emerald-500">Disalin</span>
                              </>
                            ) : (
                              <>
                                <Copy className="w-3 h-3" />
                                <span>Salin</span>
                              </>
                            )}
                          </button>
                          <button
                            type="button"
                            disabled={isGenerating}
                            onClick={() => handleQuickSummarize(replyText)}
                            className="hover:text-sky-600 dark:hover:text-sky-400 disabled:opacity-50 transition-colors cursor-pointer"
                          >
                            Ringkas
                          </button>
                          <button
                            type="button"
                            disabled={isGenerating}
                            onClick={() => handleQuickTranslate(replyText)}
                            className="inline-flex items-center gap-1 hover:text-sky-600 dark:hover:text-sky-400 disabled:opacity-50 transition-colors cursor-pointer"
                          >
                            <Languages className="w-3 h-3" />
                            <span>Terjemahkan</span>
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setVoiceDraftScript(replyText.slice(0, 1800));
                              setActiveView('voice');
                            }}
                            className="inline-flex items-center gap-1 hover:text-sky-600 dark:hover:text-sky-400 transition-colors cursor-pointer"
                          >
                            <Volume2 className="w-3 h-3" />
                            <span>Dengarkan</span>
                          </button>
                          <button
                            type="button"
                            disabled={isGenerating}
                            onClick={() => handleRegenerateReply(msg.id)}
                            className="inline-flex items-center gap-1 hover:text-sky-600 dark:hover:text-sky-400 disabled:opacity-50 transition-colors cursor-pointer"
                          >
                            <RefreshCw className="w-3 h-3" />
                            <span>Ulangi</span>
                          </button>
                          {replyText.startsWith('**Gagal') && (
                            <>
                              <button
                                type="button"
                                onClick={() => openApiKeysModal(msg.provider)}
                                className="inline-flex items-center gap-1 text-amber-600 dark:text-amber-400 font-medium hover:underline cursor-pointer"
                              >
                                <KeyRound className="w-3 h-3" />
                                <span>Pasang Kunci API</span>
                              </button>
                              <button
                                type="button"
                                onClick={() => setShowModelModal(true)}
                                className="inline-flex items-center gap-1 text-sky-600 dark:text-sky-400 font-medium hover:underline cursor-pointer"
                              >
                                <span>Ganti AI</span>
                              </button>
                            </>
                          )}
                        </>
                      )}
                    </div>
                  </div>
                );
              })
            )}

            {/* Live Single Streaming Reply */}
            {isGenerating && !parallelLiveReplies && (
              <div className="flex flex-col items-start gap-1.5">
                <div className="max-w-full sm:max-w-[90%] w-full sm:w-auto px-4 sm:px-5 py-3.5 rounded-2xl rounded-bl-sm border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0d1320] text-slate-900 dark:text-slate-100">
                  {streamingText ? (
                    <MarkdownRenderer content={streamingText} />
                  ) : (
                    <p className="text-sm text-slate-400">Sedang memproses jawaban...</p>
                  )}
                </div>
                <span className="text-[11px] text-slate-400 px-1">
                  {activeModelName} · Menjawab...
                </span>
              </div>
            )}

            {/* Live Parallel Streaming Replies */}
            {isGenerating && parallelLiveReplies && (
              <div className="space-y-1.5">
                {renderParallelGrid(parallelLiveReplies, 'live')}
              </div>
            )}

            <div ref={messagesEndRef} />
          </div>
        </div>

        {/* Composer Dock */}
        <div className="px-4 sm:px-6 pb-4 pt-2 border-t border-slate-200/80 dark:border-slate-800/80 bg-white/85 dark:bg-[#05080f]/85 backdrop-blur-md shrink-0 print:hidden">
          <div className="max-w-4xl mx-auto space-y-2">
            {/* Proactive Missing-Key Alert */}
            {((!currentSession.parallelMode && !activeProviderReady) ||
              (currentSession.parallelMode && missingParallelTargets.length > 0)) && (
              <div className="flex flex-wrap items-center justify-between gap-2 px-3.5 py-2 rounded-xl border border-amber-500/35 bg-amber-50 dark:bg-amber-950/30 text-amber-800 dark:text-amber-200 text-xs">
                <span className="flex items-center gap-2 min-w-0">
                  <AlertCircle className="w-3.5 h-3.5 shrink-0" />
                  <span>
                    {currentSession.parallelMode
                      ? `${missingParallelTargets.length} AI dalam Mode Paralel belum memiliki kunci API.`
                      : `${activeProviderName} belum memiliki kunci API.`}
                  </span>
                </span>
                <div className="flex items-center gap-3 shrink-0">
                  <button
                    type="button"
                    onClick={() =>
                      openApiKeysModal(
                        currentSession.parallelMode
                          ? AI_PROVIDERS.find((p) => p.id === missingParallelTargets[0]?.provider)
                              ?.shortName
                          : activeProviderName
                      )
                    }
                    className="font-semibold underline underline-offset-2 cursor-pointer whitespace-nowrap"
                  >
                    Pasang kunci
                  </button>
                  <button
                    type="button"
                    onClick={() => setShowModelModal(true)}
                    className="opacity-80 hover:opacity-100 cursor-pointer whitespace-nowrap"
                  >
                    Ganti AI
                  </button>
                </div>
              </div>
            )}

            {/* File Warning Notice */}
            {fileNotice && (
              <div className="flex items-center justify-between gap-2 px-3 py-2 rounded-xl border border-amber-500/30 bg-amber-50 dark:bg-amber-950/30 text-amber-800 dark:text-amber-300 text-xs">
                <span className="flex items-center gap-2">
                  <AlertCircle className="w-3.5 h-3.5 shrink-0" />
                  <span>{fileNotice}</span>
                </span>
                <button
                  type="button"
                  onClick={() => setFileNotice(null)}
                  className="p-0.5 cursor-pointer"
                >
                  <X className="w-3.5 h-3.5" />
                </button>
              </div>
            )}

            {/* Attachment Preview Strip */}
            {attachments.length > 0 && (
              <div className="flex items-center gap-2 overflow-x-auto pb-1">
                {attachments.map((att) => (
                  <div
                    key={att.id}
                    className="flex items-center gap-2.5 p-2 pr-2.5 rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-[#0d1320] shrink-0 max-w-[240px]"
                  >
                    {att.type === 'image' ? (
                      <img
                        src={`data:${att.mimeType};base64,${att.data}`}
                        alt={att.name}
                        className="w-9 h-9 rounded-lg object-cover shrink-0"
                      />
                    ) : (
                      <div className="w-9 h-9 rounded-lg bg-slate-200/70 dark:bg-slate-800 flex items-center justify-center shrink-0">
                        <FileIcon mimeType={att.mimeType} name={att.name} className="w-4 h-4" />
                      </div>
                    )}
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-medium truncate text-slate-900 dark:text-slate-100">
                        {att.name}
                      </p>
                      <p className="text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
                        {formatBytes(att.size)}
                      </p>
                    </div>
                    <button
                      type="button"
                      onClick={() => setAttachments((prev) => prev.filter((item) => item.id !== att.id))}
                      aria-label={`Hapus ${att.name}`}
                      className="p-1 rounded-md text-slate-400 hover:text-rose-500 hover:bg-rose-500/10 transition-colors cursor-pointer shrink-0"
                    >
                      <X className="w-3.5 h-3.5" />
                    </button>
                  </div>
                ))}
              </div>
            )}

            {/* Hidden File Inputs */}
            <input
              ref={imageInputRef}
              type="file"
              multiple
              accept="image/*"
              onChange={handleFileInputChange}
              className="hidden"
            />
            <input
              ref={fileInputRef}
              type="file"
              multiple
              accept={ACCEPTED_FILE_TYPES}
              onChange={handleFileInputChange}
              className="hidden"
            />

            {/* Main Input Surface */}
            <div className="rounded-2xl border border-slate-300/90 dark:border-slate-700/80 bg-white dark:bg-[#0d1320] focus-within:border-sky-500 focus-within:ring-2 focus-within:ring-sky-500/15 transition-all p-2">
              <textarea
                ref={textareaRef}
                rows={1}
                value={inputMessage}
                onChange={(e) => setInputMessage(e.target.value)}
                onPaste={handlePaste}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    handleSendMessage();
                  }
                }}
                placeholder={
                  attachments.length > 0
                    ? 'Tulis pertanyaan tentang file yang dilampirkan...'
                    : `Tanya ${currentSession.parallelMode ? `${parallelTargetsCount} AI` : activeModelName} atau tempel gambar & seret file ke sini...`
                }
                className="w-full px-2.5 pt-1.5 pb-2 bg-transparent text-sm sm:text-[15px] outline-none resize-none max-h-40 placeholder:text-slate-400 dark:placeholder:text-slate-500"
              />

              <div className="flex items-center justify-between gap-2 pt-1 px-1">
                <div className="flex items-center gap-1 overflow-x-auto">
                  <button
                    type="button"
                    onClick={() => imageInputRef.current?.click()}
                    title="Lampirkan foto"
                    className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors cursor-pointer whitespace-nowrap shrink-0"
                  >
                    <ImageIcon className="w-4 h-4 text-sky-600 dark:text-sky-400" />
                    <span className="hidden sm:inline">Foto</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => fileInputRef.current?.click()}
                    title="Kirim file"
                    className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors cursor-pointer whitespace-nowrap shrink-0"
                  >
                    <Paperclip className="w-4 h-4 text-sky-600 dark:text-sky-400" />
                    <span className="hidden sm:inline">File</span>
                  </button>
                  <button
                    type="button"
                    onClick={handleToggleVoiceInput}
                    title={isListening ? 'Hentikan rekaman suara' : 'Bicara untuk mengetik (Mikrofon)'}
                    className={`inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-medium transition-colors cursor-pointer whitespace-nowrap shrink-0 ${
                      isListening
                        ? 'bg-rose-500/15 text-rose-600 dark:text-rose-400'
                        : 'text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
                    }`}
                  >
                    {isListening ? (
                      <MicOff className="w-4 h-4" />
                    ) : (
                      <Mic className="w-4 h-4 text-sky-600 dark:text-sky-400" />
                    )}
                    <span className="hidden md:inline">{isListening ? 'Berhenti' : 'Suara'}</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => setUseWebSearch((prev) => !prev)}
                    title="Aktifkan pencarian web real-time untuk jawaban terbaru"
                    className={`inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-medium transition-colors cursor-pointer whitespace-nowrap shrink-0 ${
                      useWebSearch
                        ? 'bg-sky-500/15 text-sky-700 dark:text-sky-300'
                        : 'text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
                    }`}
                  >
                    <Globe className="w-4 h-4 text-sky-600 dark:text-sky-400" />
                    <span className="hidden sm:inline">Web</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => setShowTemplatesModal(true)}
                    title="Pustaka template prompt siap pakai"
                    className="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-medium text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors cursor-pointer whitespace-nowrap shrink-0"
                  >
                    <BookOpen className="w-4 h-4 text-sky-600 dark:text-sky-400" />
                    <span className="hidden md:inline">Template</span>
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      if (currentSession.parallelMode) {
                        updateCurrentSession((s) => ({ ...s, parallelMode: false }));
                      } else {
                        updateCurrentSession((s) => ({
                          ...s,
                          parallelMode: true,
                          selectedTargets:
                            s.selectedTargets && s.selectedTargets.length > 0
                              ? s.selectedTargets
                              : [{ provider: s.provider, model: s.model }],
                        }));
                        setShowModelModal(true);
                      }
                    }}
                    title="Bandingkan jawaban hingga 3 AI secara bersamaan"
                    className={`inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg text-xs font-medium transition-colors cursor-pointer whitespace-nowrap shrink-0 ${
                      currentSession.parallelMode
                        ? 'bg-sky-500/15 text-sky-700 dark:text-sky-300'
                        : 'text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800'
                    }`}
                  >
                    <Layers className="w-4 h-4 text-sky-600 dark:text-sky-400" />
                    <span className="hidden lg:inline">
                      {currentSession.parallelMode
                        ? `Paralel (${parallelTargetsCount}/3)`
                        : 'Paralel'}
                    </span>
                  </button>
                  <button
                    type="button"
                    onClick={() => setAutoFallback((prev) => !prev)}
                    title="Cadangan otomatis: alihkan ke AI siap lain jika error atau limit"
                    className={`inline-flex items-center gap-1 px-2 py-1.5 rounded-lg text-xs font-medium transition-colors cursor-pointer whitespace-nowrap shrink-0 ${
                      autoFallback
                        ? 'text-emerald-600 dark:text-emerald-400 hover:bg-emerald-500/10'
                        : 'text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
                    }`}
                  >
                    <Shield className="w-3.5 h-3.5" />
                    <span className="hidden xl:inline">{autoFallback ? 'Cadangan' : 'Manual'}</span>
                  </button>
                </div>

                {isGenerating ? (
                  <button
                    type="button"
                    onClick={handleStopGenerating}
                    aria-label="Hentikan respons"
                    className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-rose-600 hover:bg-rose-500 text-white text-xs font-medium transition-colors cursor-pointer whitespace-nowrap shrink-0"
                  >
                    <Square className="w-3.5 h-3.5 fill-current" />
                    <span>Berhenti</span>
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={() => handleSendMessage()}
                    disabled={!inputMessage.trim() && attachments.length === 0}
                    aria-label="Kirim pesan"
                    className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-sky-600 hover:bg-sky-500 disabled:bg-slate-200 dark:disabled:bg-slate-800 disabled:text-slate-400 dark:disabled:text-slate-600 text-white text-xs font-medium transition-colors cursor-pointer disabled:cursor-not-allowed whitespace-nowrap shrink-0"
                  >
                    <Send className="w-3.5 h-3.5" />
                    <span>Kirim</span>
                  </button>
                )}
              </div>
            </div>

            <div className="flex flex-wrap items-center justify-center gap-x-2 gap-y-0.5 text-[11px] text-slate-400 text-center">
              <span>Enter kirim · Shift+Enter baris baru · Ctrl+K perintah cepat</span>
              {estimatedPromptTokens > 0 && (
                <span className="font-mono tabular-nums text-sky-600/80 dark:text-sky-400/80">
                  · ~{estimatedPromptTokens} token
                </span>
              )}
              {useWebSearch && (
                <span className="text-sky-600 dark:text-sky-400">· Web aktif</span>
              )}
            </div>
          </div>
        </div>
        </>
        )}

        {/* Mobile Bottom Studio Switcher (Thumb-ergonomic, md:hidden) */}
        <nav
          aria-label="Navigasi Studio Mobile"
          className="md:hidden h-14 px-2 border-t border-slate-200/90 dark:border-slate-800/80 bg-white/95 dark:bg-[#070b14]/95 backdrop-blur-md grid grid-cols-4 gap-1 shrink-0 print:hidden z-20"
        >
          {(
            [
              { id: 'chat', label: 'Chat', icon: MessageSquare },
              { id: 'image', label: 'Gambar', icon: ImageIcon },
              { id: 'voice', label: 'Suara', icon: Volume2 },
              { id: 'animation', label: 'Animasi', icon: Film },
            ] as const
          ).map((tab) => {
            const Icon = tab.icon;
            const active = activeView === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => setActiveView(tab.id)}
                className={`min-h-[44px] flex flex-col items-center justify-center gap-0.5 rounded-xl text-[11px] font-medium transition-colors cursor-pointer whitespace-nowrap ${
                  active
                    ? 'bg-sky-500/12 text-sky-600 dark:text-sky-400'
                    : 'text-slate-500 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                }`}
              >
                <Icon className="w-4 h-4 shrink-0" />
                <span>{tab.label}</span>
              </button>
            );
          })}
        </nav>
      </main>

      {/* MODALS (lazy-loaded on demand) */}
      <Suspense fallback={null}>
        {showApiKeysModal && (
          <ApiKeyModal
            isOpen={showApiKeysModal}
            onClose={() => setShowApiKeysModal(false)}
            apiKeys={apiKeys}
            onChangeApiKeys={setApiKeys}
            hasServerGeminiKey={hasServerGeminiKey}
            initialSearch={apiKeysSearch}
          />
        )}

        {showModelModal && (
          <ModelPickerModal
            isOpen={showModelModal}
            onClose={() => setShowModelModal(false)}
            initialFilter={modelPickerFilter}
            currentProvider={currentSession.provider}
            currentModel={currentSession.model}
            parallelMode={Boolean(currentSession.parallelMode)}
            selectedTargets={
              currentSession.selectedTargets || [
                { provider: 'gemini', model: 'gemini-helium' },
              ]
            }
            apiKeys={apiKeys}
            hasServerGeminiKey={hasServerGeminiKey}
            onSelectSingle={(provider, model) =>
              updateCurrentSession((s) => ({
                ...s,
                provider,
                model,
                parallelMode: false,
              }))
            }
            onToggleParallelMode={(enabled) =>
              updateCurrentSession((s) => ({
                ...s,
                parallelMode: enabled,
                selectedTargets:
                  s.selectedTargets && s.selectedTargets.length > 0
                    ? s.selectedTargets
                    : [{ provider: s.provider, model: s.model }],
              }))
            }
            onChangeTargets={(targets) =>
              updateCurrentSession((s) => ({ ...s, selectedTargets: targets }))
            }
            onOpenApiKeys={(query) => openApiKeysModal(query)}
          />
        )}

        {showQuickGuide && (
          <QuickGuideModal
            isOpen={showQuickGuide}
            onClose={() => setShowQuickGuide(false)}
            onOpenApiKeys={() => openApiKeysModal()}
            onOpenModelPicker={() => setShowModelModal(true)}
            onSwitchView={(view) => setActiveView(view)}
          />
        )}

        {showSystemPromptModal && (
          <SystemPromptModal
            isOpen={showSystemPromptModal}
            onClose={() => setShowSystemPromptModal(false)}
            value={currentSession.systemInstruction || ''}
            onChange={(value) =>
              updateCurrentSession((s) => ({ ...s, systemInstruction: value }))
            }
            profile={userProfile}
            onChangeProfile={setUserProfile}
            initialTab={systemModalTab}
          />
        )}

        {showTemplatesModal && (
          <PromptTemplatesModal
            isOpen={showTemplatesModal}
            onClose={() => setShowTemplatesModal(false)}
            onSelectTemplate={(tplPrompt) => {
              setActiveView('chat');
              setInputMessage(tplPrompt);
              setTimeout(() => textareaRef.current?.focus(), 40);
            }}
          />
        )}

        {showCommandPalette && (
          <CommandPaletteModal
            isOpen={showCommandPalette}
            onClose={() => setShowCommandPalette(false)}
            sessions={sessions}
            apiKeys={apiKeys}
            hasServerGeminiKey={hasServerGeminiKey}
            darkMode={darkMode}
            onToggleDarkMode={() => setDarkMode((prev) => !prev)}
            onSwitchView={(view) => setActiveView(view)}
            onNewChat={() => {
              setActiveView('chat');
              handleCreateNewChat();
            }}
            onSelectSession={(id) => setCurrentSessionId(id)}
            onSelectProvider={(provider, model) =>
              updateCurrentSession((s) => ({
                ...s,
                provider,
                model,
                parallelMode: false,
              }))
            }
            onOpenApiKeys={() => openApiKeysModal()}
            onOpenTemplates={() => setShowTemplatesModal(true)}
            onOpenProfile={() => openSystemModal('profile')}
          />
        )}
      </Suspense>
      <OfflineIndicator />
    </div>
  );
}
