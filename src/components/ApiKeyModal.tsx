import React, { useEffect, useState } from 'react';
import {
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  ClipboardPaste,
  ExternalLink,
  Eye,
  EyeOff,
  KeyRound,
  Loader2,
  Search,
  ShieldCheck,
  Trash2,
  X,
  AlertCircle,
} from 'lucide-react';
import {
  AI_PROVIDERS,
  ApiKeysState,
  CUSTOM_PRESETS,
  HF_PROVIDER_CONFIG,
  ProviderConfig,
  ProviderId,
  getProviderApiKey,
  isProviderReady,
  setProviderApiKey,
} from '../types';
import {
  DEFAULT_APK_BACKEND_URL,
  apiUrl,
  getSavedServerUrl,
  isNativeApp,
  normalizeBaseUrl,
  setSavedServerUrl,
} from '../lib/api';

interface ApiKeyModalProps {
  isOpen: boolean;
  onClose: () => void;
  apiKeys: ApiKeysState;
  onChangeApiKeys: (next: ApiKeysState) => void;
  hasServerGeminiKey: boolean;
  initialSearch?: string;
}

type FilterTab = 'all' | 'free' | 'open' | 'connected' | 'custom';

interface TestResult {
  status: 'idle' | 'testing' | 'ok' | 'error';
  message?: string;
}

export default function ApiKeyModal({
  isOpen,
  onClose,
  apiKeys,
  onChangeApiKeys,
  hasServerGeminiKey,
  initialSearch = '',
}: ApiKeyModalProps) {
  const [filter, setFilter] = useState<FilterTab>('all');
  const [search, setSearch] = useState('');
  const [visibleKeys, setVisibleKeys] = useState<Record<string, boolean>>({});
  const [openGuides, setOpenGuides] = useState<Record<string, boolean>>({
    gemini: true,
    groq: true,
    huggingface: true,
  });
  const [testResults, setTestResults] = useState<Record<string, TestResult>>({});
  const [savedNotice, setSavedNotice] = useState(false);
  const [pasteNotice, setPasteNotice] = useState<string | null>(null);
  const [serverUrlInput, setServerUrlInput] = useState(() => getSavedServerUrl());
  const [serverTest, setServerTest] = useState<TestResult>({ status: 'idle' });

  useEffect(() => {
    if (isOpen) {
      if (initialSearch.trim()) {
        setSearch(initialSearch.trim());
        setFilter('all');
      }
    } else {
      setSearch('');
      setPasteNotice(null);
    }
  }, [isOpen, initialSearch]);

  if (!isOpen) return null;

  const getKeyValue = (id: ProviderId): string => getProviderApiKey(id, apiKeys);

  const setKeyValue = (id: ProviderId, value: string) => {
    onChangeApiKeys(setProviderApiKey(apiKeys, id, value));
    setTestResults((prev) => ({ ...prev, [id]: { status: 'idle' } }));
  };

  const handlePaste = async (id: ProviderId) => {
    try {
      const text = await navigator.clipboard.readText();
      if (text && text.trim()) {
        setKeyValue(id, text.trim());
        setPasteNotice(null);
      } else {
        setPasteNotice('Clipboard kosong. Salin kunci API terlebih dahulu.');
      }
    } catch {
      setPasteNotice('Browser membatasi tempel otomatis. Klik kotak kunci lalu tekan Ctrl+V / tahan → Tempel.');
    }
  };

  const handleQuickJump = (providerSearch: string, guideKey: string) => {
    setFilter('all');
    setSearch(providerSearch);
    setOpenGuides((prev) => ({ ...prev, [guideKey]: true }));
    setTimeout(() => {
      document.getElementById(`key-input-${guideKey}`)?.focus();
    }, 60);
  };

  const handleTestConnection = async (provider: ProviderConfig) => {
    setTestResults((prev) => ({
      ...prev,
      [provider.id]: { status: 'testing', message: 'Menguji koneksi...' },
    }));

    try {
      const res = await fetch(apiUrl('/api/test-key'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          provider: provider.id,
          apiKey: getKeyValue(provider.id),
          customEndpoint: provider.id === 'custom' ? apiKeys.customEndpoint : undefined,
          model: provider.id === 'custom' ? apiKeys.customModel : provider.models[0]?.id,
        }),
      });
      const data = await res.json().catch(() => ({ ok: false, message: 'Gagal membaca respons server.' }));
      setTestResults((prev) => ({
        ...prev,
        [provider.id]: {
          status: data.ok ? 'ok' : 'error',
          message: data.message || (data.ok ? 'Terhubung.' : 'Koneksi gagal.'),
        },
      }));
    } catch (err: any) {
      setTestResults((prev) => ({
        ...prev,
        [provider.id]: {
          status: 'error',
          message: err?.message || 'Tidak dapat menghubungi server.',
        },
      }));
    }
  };

  const handleTestHuggingFace = async () => {
    setTestResults((prev) => ({
      ...prev,
      huggingface: { status: 'testing', message: 'Menguji token Hugging Face...' },
    }));
    try {
      const res = await fetch(apiUrl('/api/test-key'), {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          provider: 'huggingface',
          apiKey: apiKeys.huggingface,
        }),
      });
      const data = await res.json().catch(() => ({ ok: false, message: 'Gagal membaca respons server.' }));
      setTestResults((prev) => ({
        ...prev,
        huggingface: {
          status: data.ok ? 'ok' : 'error',
          message: data.message || (data.ok ? 'Token valid.' : 'Token tidak valid.'),
        },
      }));
    } catch (err: any) {
      setTestResults((prev) => ({
        ...prev,
        huggingface: {
          status: 'error',
          message: err?.message || 'Tidak dapat menghubungi server.',
        },
      }));
    }
  };

  const handlePasteHuggingFace = async () => {
    try {
      const text = await navigator.clipboard.readText();
      if (text && text.trim()) {
        onChangeApiKeys({ ...apiKeys, huggingface: text.trim() });
        setTestResults((prev) => ({ ...prev, huggingface: { status: 'idle' } }));
        setPasteNotice(null);
      } else {
        setPasteNotice('Clipboard kosong. Salin token Hugging Face terlebih dahulu.');
      }
    } catch {
      setPasteNotice('Browser membatasi tempel otomatis. Klik kotak token lalu tekan Ctrl+V / tahan → Tempel.');
    }
  };

  const handleSaveAndClose = () => {
    setSavedNotice(true);
    setTimeout(() => {
      setSavedNotice(false);
      onClose();
    }, 350);
  };

  const connectedCount = AI_PROVIDERS.filter((p) =>
    isProviderReady(p.id, apiKeys, hasServerGeminiKey)
  ).length;

  const filteredProviders = AI_PROVIDERS.filter((provider) => {
    const matchesSearch =
      provider.name.toLowerCase().includes(search.toLowerCase()) ||
      provider.description.toLowerCase().includes(search.toLowerCase()) ||
      provider.models.some((m) => m.name.toLowerCase().includes(search.toLowerCase()));

    if (!matchesSearch) return false;
    if (filter === 'free') return provider.category === 'free';
    if (filter === 'open') return Boolean(provider.supportsUncensored);
    if (filter === 'custom') return provider.category === 'custom';
    if (filter === 'connected') return isProviderReady(provider.id, apiKeys, hasServerGeminiKey);
    return true;
  });

  const tabs: { id: FilterTab; label: string }[] = [
    { id: 'all', label: 'Semua' },
    { id: 'free', label: 'Gratis' },
    { id: 'open', label: 'Terbuka' },
    { id: 'connected', label: `Siap Pakai (${connectedCount})` },
    { id: 'custom', label: 'Kustom' },
  ];

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-6 bg-slate-950/70 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="apikey-modal-title"
      onClick={onClose}
    >
      <div
        className="w-full max-w-4xl max-h-[90vh] flex flex-col rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0b101c] text-slate-900 dark:text-slate-100 shadow-2xl overflow-hidden animate-rise"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="px-5 sm:px-6 py-4 border-b border-slate-200 dark:border-slate-800/90 flex items-start justify-between gap-4 shrink-0">
          <div className="space-y-1">
            <div className="flex items-center gap-2.5">
              <KeyRound className="w-5 h-5 text-sky-600 dark:text-sky-400 shrink-0" />
              <h2 id="apikey-modal-title" className="text-lg sm:text-xl font-semibold font-display tracking-tight">
                Pusat Kunci API
              </h2>
            </div>
            <p className="text-xs sm:text-sm text-slate-500 dark:text-slate-400">
              {connectedCount} dari {AI_PROVIDERS.length} penyedia siap dipakai · Tempel kunci dari AI mana pun lalu uji koneksinya langsung.
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Tutup pengaturan kunci API"
            className="p-2 rounded-xl text-slate-500 hover:text-slate-900 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-slate-800/80 transition-colors cursor-pointer shrink-0"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Toolbar: Filter tabs + Search */}
        <div className="px-5 sm:px-6 py-3 border-b border-slate-200/80 dark:border-slate-800/70 flex flex-col sm:flex-row sm:items-center justify-between gap-3 shrink-0 bg-slate-50/70 dark:bg-[#080c14]">
          <div className="flex items-center gap-1 p-1 rounded-xl bg-slate-200/70 dark:bg-slate-900 overflow-x-auto">
            {tabs.map((tab) => {
              const active = filter === tab.id;
              return (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setFilter(tab.id)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-medium transition-all whitespace-nowrap shrink-0 cursor-pointer ${
                    active
                      ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-white shadow-sm'
                      : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                  }`}
                >
                  {tab.label}
                </button>
              );
            })}
          </div>

          <div className="flex items-center gap-2 px-3 py-1.5 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-950/70 focus-within:border-sky-500 sm:w-64 transition-colors">
            <Search className="w-4 h-4 text-slate-400 shrink-0" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Cari penyedia AI..."
              className="w-full bg-transparent text-sm outline-none placeholder:text-slate-400 dark:placeholder:text-slate-500"
            />
            {search && (
              <button
                type="button"
                onClick={() => setSearch('')}
                aria-label="Hapus pencarian"
                className="text-slate-400 hover:text-slate-700 dark:hover:text-slate-200 cursor-pointer shrink-0"
              >
                <X className="w-3.5 h-3.5" />
              </button>
            )}
          </div>
        </div>

        {/* Beginner Explanation & Easiest Free Picks */}
        <div className="px-5 sm:px-6 py-3 border-b border-slate-200/70 dark:border-slate-800/60 bg-sky-50/50 dark:bg-sky-950/15 space-y-2.5 shrink-0">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
            <div className="space-y-0.5">
              <p className="text-xs font-semibold text-slate-900 dark:text-white">
                Apa itu Kunci API? (Gratis &amp; Aman)
              </p>
              <p className="text-[11px] sm:text-xs text-slate-600 dark:text-slate-400 leading-relaxed">
                Kunci API adalah kode akses gratis dari Google/Groq agar aplikasi terhubung langsung ke AI. Tanpa kartu kredit dan hanya tersimpan di perangkat Anda.
              </p>
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-1.5 text-xs">
            <span className="text-[11px] font-medium text-slate-500 dark:text-slate-400 mr-1">
              Pilihan termudah:
            </span>
            <button
              type="button"
              onClick={() => handleQuickJump('Google Gemini', 'gemini')}
              className="px-2.5 py-1 rounded-lg border border-sky-500/35 bg-white dark:bg-[#0d1320] text-sky-700 dark:text-sky-300 font-medium hover:border-sky-500 transition-colors cursor-pointer whitespace-nowrap"
            >
              1. Google Gemini (Gratis)
            </button>
            <button
              type="button"
              onClick={() => handleQuickJump('Groq', 'groq')}
              className="px-2.5 py-1 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#0d1320] text-slate-700 dark:text-slate-200 font-medium hover:border-sky-500 transition-colors cursor-pointer whitespace-nowrap"
            >
              2. Groq (Super Cepat)
            </button>
            <button
              type="button"
              onClick={() => handleQuickJump('Hugging Face', 'huggingface')}
              className="px-2.5 py-1 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#0d1320] text-slate-700 dark:text-slate-200 font-medium hover:border-sky-500 transition-colors cursor-pointer whitespace-nowrap"
            >
              3. Hugging Face (Gambar &amp; Suara)
            </button>
          </div>
          {pasteNotice && (
            <p className="text-[11px] text-amber-600 dark:text-amber-400 font-medium">
              {pasteNotice}
            </p>
          )}
        </div>

        {/* Body: Clean Provider Grid */}
        <div className="flex-1 overflow-y-auto p-5 sm:p-6">
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {filteredProviders.map((provider) => {
              const value = getKeyValue(provider.id);
              const isVisible = Boolean(visibleKeys[provider.id]);
              const isGuideOpen = Boolean(openGuides[provider.id]);
              const isReady = isProviderReady(provider.id, apiKeys, hasServerGeminiKey);
              const test = testResults[provider.id] || { status: 'idle' };

              let statusText = 'Belum diisi';
              let statusTone = 'text-slate-500 dark:text-slate-400';
              if (provider.id === 'gemini' && !value.trim() && hasServerGeminiKey) {
                statusText = 'Aktif · Kunci bawaan';
                statusTone = 'text-emerald-600 dark:text-emerald-400';
              } else if (isReady) {
                statusText = provider.id === 'custom' && !value.trim() ? 'URL siap' : 'Tersimpan';
                statusTone = 'text-sky-600 dark:text-sky-400';
              }

              return (
                <section
                  key={provider.id}
                  className={`flex flex-col justify-between p-4 sm:p-5 rounded-xl border transition-colors ${
                    isReady
                      ? 'border-sky-500/35 dark:border-sky-500/30 bg-sky-50/40 dark:bg-sky-950/10'
                      : 'border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/40'
                  }`}
                >
                  <div className="space-y-3">
                    {/* Title Row */}
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <h3 className="text-base font-semibold font-display text-slate-900 dark:text-white truncate">
                          {provider.name}
                        </h3>
                        <div className="flex items-center flex-wrap gap-1.5 mt-0.5 text-xs">
                          <span className={`font-medium ${statusTone}`}>{statusText}</span>
                          <span aria-hidden="true" className="text-slate-300 dark:text-slate-700">·</span>
                          <span className="text-slate-500 dark:text-slate-400">{provider.tierLabel}</span>
                        </div>
                      </div>
                      <a
                        href={provider.getKeyUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-medium text-sky-700 dark:text-sky-400 hover:bg-sky-100/70 dark:hover:bg-sky-900/30 transition-colors whitespace-nowrap shrink-0"
                      >
                        <span>{provider.getKeyLabel}</span>
                        <ExternalLink className="w-3 h-3" />
                      </a>
                    </div>

                    <p className="text-xs leading-relaxed text-slate-600 dark:text-slate-400">
                      {provider.description}
                    </p>

                    {/* Custom Endpoint Extra Controls */}
                    {provider.id === 'custom' && (
                      <div className="space-y-2.5 pt-1">
                        <div className="flex flex-wrap gap-1.5">
                          {CUSTOM_PRESETS.map((preset) => (
                            <button
                              key={preset.label}
                              type="button"
                              onClick={() => {
                                onChangeApiKeys({
                                  ...apiKeys,
                                  customEndpoint: preset.endpoint,
                                  customModel: preset.model,
                                });
                                setTestResults((prev) => ({ ...prev, custom: { status: 'idle' } }));
                              }}
                              className="px-2.5 py-1 rounded-md text-xs font-medium border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-300 hover:border-sky-500/60 hover:text-sky-600 dark:hover:text-sky-300 transition-colors cursor-pointer whitespace-nowrap"
                            >
                              {preset.label}
                            </button>
                          ))}
                        </div>

                        <div className="grid grid-cols-1 gap-2">
                          <div>
                            <label className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1">
                              URL Endpoint (OpenAI-compatible)
                            </label>
                            <input
                              type="url"
                              value={apiKeys.customEndpoint}
                              onChange={(e) =>
                                onChangeApiKeys({ ...apiKeys, customEndpoint: e.target.value })
                              }
                              placeholder="https://openrouter.ai/api/v1"
                              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 font-mono text-xs text-slate-900 dark:text-slate-100 outline-none focus:border-sky-500"
                            />
                          </div>
                          <div>
                            <label className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1">
                              ID Model Kustom
                            </label>
                            <input
                              type="text"
                              value={apiKeys.customModel}
                              onChange={(e) =>
                                onChangeApiKeys({ ...apiKeys, customModel: e.target.value })
                              }
                              placeholder="meta-llama/llama-3.3-70b-instruct:free"
                              className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 font-mono text-xs text-slate-900 dark:text-slate-100 outline-none focus:border-sky-500"
                            />
                          </div>
                        </div>
                      </div>
                    )}

                    {/* API Key Input with Show/Paste/Clear */}
                    <div>
                      <label
                        htmlFor={`key-input-${provider.id}`}
                        className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1"
                      >
                        Kunci API {provider.shortName}
                      </label>
                      <div className="flex items-center gap-1 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/90 px-2.5 py-1.5 focus-within:border-sky-500 focus-within:ring-2 focus-within:ring-sky-500/15 transition-all">
                        <input
                          id={`key-input-${provider.id}`}
                          type={isVisible ? 'text' : 'password'}
                          value={value}
                          onChange={(e) => setKeyValue(provider.id, e.target.value)}
                          placeholder={provider.placeholder}
                          autoComplete="off"
                          spellCheck={false}
                          className="flex-1 min-w-0 bg-transparent font-mono text-xs sm:text-[13px] py-1 text-slate-900 dark:text-slate-100 outline-none placeholder:font-sans placeholder:text-slate-400 dark:placeholder:text-slate-500"
                        />
                        <button
                          type="button"
                          onClick={() => handlePaste(provider.id)}
                          title="Tempel dari clipboard"
                          className="p-1.5 rounded-lg text-slate-500 hover:text-sky-600 dark:hover:text-sky-400 hover:bg-slate-200/70 dark:hover:bg-slate-800 transition-colors cursor-pointer shrink-0"
                        >
                          <ClipboardPaste className="w-4 h-4" />
                        </button>
                        <button
                          type="button"
                          onClick={() =>
                            setVisibleKeys((prev) => ({ ...prev, [provider.id]: !isVisible }))
                          }
                          title={isVisible ? 'Sembunyikan kunci' : 'Tampilkan kunci'}
                          className="p-1.5 rounded-lg text-slate-500 hover:text-slate-900 dark:hover:text-white hover:bg-slate-200/70 dark:hover:bg-slate-800 transition-colors cursor-pointer shrink-0"
                        >
                          {isVisible ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                        </button>
                        {value && (
                          <button
                            type="button"
                            onClick={() => setKeyValue(provider.id, '')}
                            title="Hapus kunci"
                            className="p-1.5 rounded-lg text-slate-500 hover:text-red-500 hover:bg-red-50 dark:hover:bg-red-950/40 transition-colors cursor-pointer shrink-0"
                          >
                            <Trash2 className="w-4 h-4" />
                          </button>
                        )}
                      </div>
                    </div>

                    {/* Test Result Feedback */}
                    {test.status !== 'idle' && (
                      <div
                        className={`flex items-start gap-2 text-xs leading-snug ${
                          test.status === 'ok'
                            ? 'text-emerald-600 dark:text-emerald-400'
                            : test.status === 'error'
                            ? 'text-rose-600 dark:text-rose-400'
                            : 'text-slate-500 dark:text-slate-400'
                        }`}
                      >
                        {test.status === 'testing' && (
                          <Loader2 className="w-3.5 h-3.5 animate-spin shrink-0 mt-0.5" />
                        )}
                        {test.status === 'ok' && (
                          <CheckCircle2 className="w-3.5 h-3.5 shrink-0 mt-0.5" />
                        )}
                        {test.status === 'error' && (
                          <AlertCircle className="w-3.5 h-3.5 shrink-0 mt-0.5" />
                        )}
                        <span className="break-words min-w-0">{test.message}</span>
                      </div>
                    )}
                  </div>

                  {/* Card Footer: Quick Guide & Test Connection */}
                  <div className="flex items-center justify-between gap-2 pt-3 mt-3 border-t border-slate-200/70 dark:border-slate-800/70">
                    <button
                      type="button"
                      onClick={() =>
                        setOpenGuides((prev) => ({ ...prev, [provider.id]: !isGuideOpen }))
                      }
                      className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 transition-colors cursor-pointer whitespace-nowrap"
                    >
                      <span>Cara dapat key</span>
                      {isGuideOpen ? (
                        <ChevronUp className="w-3.5 h-3.5" />
                      ) : (
                        <ChevronDown className="w-3.5 h-3.5" />
                      )}
                    </button>

                    <button
                      type="button"
                      onClick={() => handleTestConnection(provider)}
                      disabled={test.status === 'testing'}
                      className="px-3 py-1.5 rounded-lg text-xs font-medium border border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:border-sky-500 hover:text-sky-600 dark:hover:text-sky-400 disabled:opacity-50 transition-colors cursor-pointer whitespace-nowrap shrink-0"
                    >
                      {test.status === 'testing' ? 'Menguji...' : 'Tes Koneksi'}
                    </button>
                  </div>

                  {isGuideOpen && (
                    <ol className="mt-3 pt-3 border-t border-dashed border-slate-200 dark:border-slate-800 space-y-1.5 text-xs text-slate-600 dark:text-slate-400 list-decimal pl-4">
                      {provider.steps.map((step, idx) => (
                        <li key={idx} className="leading-relaxed">
                          {step}
                        </li>
                      ))}
                    </ol>
                  )}
                </section>
              );
            })}
          </div>

          {/* Dedicated Open-Source Media Token Card (Hugging Face) */}
          {(filter === 'all' || filter === 'free' || (filter === 'connected' && apiKeys.huggingface.trim())) &&
            (!search.trim() ||
              'hugging face kokoro wan ltx video cogvideox hunyuan open source suara animasi'.includes(
                search.toLowerCase()
              )) && (() => {
              const hfReady = Boolean(apiKeys.huggingface.trim());
              const hfVisible = Boolean(visibleKeys.huggingface);
              const hfGuideOpen = Boolean(openGuides.huggingface);
              const hfTest = testResults.huggingface || { status: 'idle' };

              return (
                <section
                  className={`mt-4 p-4 sm:p-5 rounded-xl border transition-colors ${
                    hfReady
                      ? 'border-sky-500/35 dark:border-sky-500/30 bg-sky-50/40 dark:bg-sky-950/10'
                      : 'border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-900/40'
                  }`}
                >
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <h3 className="text-base font-semibold font-display text-slate-900 dark:text-white">
                        {HF_PROVIDER_CONFIG.name}
                      </h3>
                      <div className="flex items-center flex-wrap gap-1.5 mt-0.5 text-xs">
                        <span
                          className={`font-medium ${
                            hfReady
                              ? 'text-sky-600 dark:text-sky-400'
                              : 'text-slate-500 dark:text-slate-400'
                          }`}
                        >
                          {hfReady ? 'Tersimpan' : 'Belum diisi'}
                        </span>
                        <span aria-hidden="true" className="text-slate-300 dark:text-slate-700">·</span>
                        <span className="text-slate-500 dark:text-slate-400">
                          {HF_PROVIDER_CONFIG.tierLabel}
                        </span>
                      </div>
                    </div>
                    <a
                      href={HF_PROVIDER_CONFIG.getKeyUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-lg text-xs font-medium text-sky-700 dark:text-sky-400 hover:bg-sky-100/70 dark:hover:bg-sky-900/30 transition-colors whitespace-nowrap shrink-0"
                    >
                      <span>{HF_PROVIDER_CONFIG.getKeyLabel}</span>
                      <ExternalLink className="w-3 h-3" />
                    </a>
                  </div>

                  <p className="text-xs leading-relaxed text-slate-600 dark:text-slate-400 mt-2.5">
                    {HF_PROVIDER_CONFIG.description}
                  </p>

                  <div className="mt-3">
                    <label
                      htmlFor="key-input-huggingface"
                      className="block text-xs font-medium text-slate-600 dark:text-slate-400 mb-1"
                    >
                      Access Token Hugging Face
                    </label>
                    <div className="flex items-center gap-1 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/90 px-2.5 py-1.5 focus-within:border-sky-500 focus-within:ring-2 focus-within:ring-sky-500/15 transition-all">
                      <input
                        id="key-input-huggingface"
                        type={hfVisible ? 'text' : 'password'}
                        value={apiKeys.huggingface}
                        onChange={(e) => {
                          onChangeApiKeys({ ...apiKeys, huggingface: e.target.value });
                          setTestResults((prev) => ({ ...prev, huggingface: { status: 'idle' } }));
                        }}
                        placeholder={HF_PROVIDER_CONFIG.placeholder}
                        autoComplete="off"
                        spellCheck={false}
                        className="flex-1 min-w-0 bg-transparent font-mono text-xs sm:text-[13px] py-1 text-slate-900 dark:text-slate-100 outline-none placeholder:font-sans placeholder:text-slate-400 dark:placeholder:text-slate-500"
                      />
                      <button
                        type="button"
                        onClick={handlePasteHuggingFace}
                        title="Tempel dari clipboard"
                        className="p-1.5 rounded-lg text-slate-500 hover:text-sky-600 dark:hover:text-sky-400 hover:bg-slate-200/70 dark:hover:bg-slate-800 transition-colors cursor-pointer shrink-0"
                      >
                        <ClipboardPaste className="w-4 h-4" />
                      </button>
                      <button
                        type="button"
                        onClick={() =>
                          setVisibleKeys((prev) => ({ ...prev, huggingface: !hfVisible }))
                        }
                        title={hfVisible ? 'Sembunyikan token' : 'Tampilkan token'}
                        className="p-1.5 rounded-lg text-slate-500 hover:text-slate-900 dark:hover:text-white hover:bg-slate-200/70 dark:hover:bg-slate-800 transition-colors cursor-pointer shrink-0"
                      >
                        {hfVisible ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                      </button>
                      {apiKeys.huggingface && (
                        <button
                          type="button"
                          onClick={() => {
                            onChangeApiKeys({ ...apiKeys, huggingface: '' });
                            setTestResults((prev) => ({ ...prev, huggingface: { status: 'idle' } }));
                          }}
                          title="Hapus token"
                          className="p-1.5 rounded-lg text-slate-500 hover:text-red-500 hover:bg-red-50 dark:hover:bg-red-950/40 transition-colors cursor-pointer shrink-0"
                        >
                          <Trash2 className="w-4 h-4" />
                        </button>
                      )}
                    </div>
                  </div>

                  {hfTest.status !== 'idle' && (
                    <div
                      className={`flex items-start gap-2 text-xs leading-snug mt-2.5 ${
                        hfTest.status === 'ok'
                          ? 'text-emerald-600 dark:text-emerald-400'
                          : hfTest.status === 'error'
                          ? 'text-rose-600 dark:text-rose-400'
                          : 'text-slate-500 dark:text-slate-400'
                      }`}
                    >
                      {hfTest.status === 'testing' && (
                        <Loader2 className="w-3.5 h-3.5 animate-spin shrink-0 mt-0.5" />
                      )}
                      {hfTest.status === 'ok' && (
                        <CheckCircle2 className="w-3.5 h-3.5 shrink-0 mt-0.5" />
                      )}
                      {hfTest.status === 'error' && (
                        <AlertCircle className="w-3.5 h-3.5 shrink-0 mt-0.5" />
                      )}
                      <span className="break-words min-w-0">{hfTest.message}</span>
                    </div>
                  )}

                  <div className="flex items-center justify-between gap-2 pt-3 mt-3 border-t border-slate-200/70 dark:border-slate-800/70">
                    <button
                      type="button"
                      onClick={() =>
                        setOpenGuides((prev) => ({ ...prev, huggingface: !hfGuideOpen }))
                      }
                      className="inline-flex items-center gap-1 text-xs font-medium text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 transition-colors cursor-pointer whitespace-nowrap"
                    >
                      <span>Cara dapat token</span>
                      {hfGuideOpen ? (
                        <ChevronUp className="w-3.5 h-3.5" />
                      ) : (
                        <ChevronDown className="w-3.5 h-3.5" />
                      )}
                    </button>

                    <button
                      type="button"
                      onClick={handleTestHuggingFace}
                      disabled={hfTest.status === 'testing'}
                      className="px-3 py-1.5 rounded-lg text-xs font-medium border border-slate-300 dark:border-slate-700 text-slate-700 dark:text-slate-200 hover:border-sky-500 hover:text-sky-600 dark:hover:text-sky-400 disabled:opacity-50 transition-colors cursor-pointer whitespace-nowrap shrink-0"
                    >
                      {hfTest.status === 'testing' ? 'Menguji...' : 'Tes Koneksi'}
                    </button>
                  </div>

                  {hfGuideOpen && (
                    <ol className="mt-3 pt-3 border-t border-dashed border-slate-200 dark:border-slate-800 space-y-1.5 text-xs text-slate-600 dark:text-slate-400 list-decimal pl-4">
                      {HF_PROVIDER_CONFIG.steps.map((step, idx) => (
                        <li key={idx} className="leading-relaxed">
                          {step}
                        </li>
                      ))}
                    </ol>
                  )}
                </section>
              );
            })()}

          {filteredProviders.length === 0 && (
            <div className="py-12 text-center space-y-2">
              <p className="text-sm font-medium text-slate-700 dark:text-slate-300">
                Tidak ada penyedia AI yang cocok.
              </p>
              <button
                type="button"
                onClick={() => {
                  setFilter('all');
                  setSearch('');
                }}
                className="text-xs font-medium text-sky-600 dark:text-sky-400 hover:underline cursor-pointer"
              >
                Reset filter pencarian
              </button>
            </div>
          )}

          {/* Server Backend (APK / Mobile) */}
          <section className="p-4 rounded-2xl border border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-[#0d1320]/70 space-y-2.5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h3 className="text-xs font-semibold font-display text-slate-900 dark:text-white">
                  URL Server Backend (APK / Mobile)
                </h3>
                <p className="text-[11px] text-slate-500 dark:text-slate-400">
                  {isNativeApp()
                    ? 'Dipakai oleh aplikasi Android untuk menghubungi proxy API AI.'
                    : 'Opsional. Biarkan kosong jika memakai aplikasi versi web.'}
                </p>
              </div>
              <button
                type="button"
                onClick={async () => {
                  const trimmed = serverUrlInput.trim();
                  if (trimmed && !normalizeBaseUrl(trimmed)) {
                    setServerTest({ status: 'error', message: 'URL harus diawali http:// atau https://' });
                    return;
                  }
                  const saved = setSavedServerUrl(trimmed);
                  setServerUrlInput(saved);
                  setServerTest({ status: 'testing', message: 'Menguji server...' });
                  try {
                    const r = await fetch(apiUrl('/api/status'));
                    if (!r.ok) throw new Error(`HTTP ${r.status}`);
                    const d = await r.json();
                    setServerTest({
                      status: 'ok',
                      message: d?.hasServerGeminiKey
                        ? 'Server aktif & Gemini bawaan siap!'
                        : 'Server aktif (isi kunci API pribadi di atas).',
                    });
                  } catch (err: any) {
                    setServerTest({
                      status: 'error',
                      message: err?.message || 'Server tidak dapat dijangkau.',
                    });
                  }
                }}
                className="px-3 py-1.5 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#080c14] hover:border-sky-500/50 text-xs font-medium text-slate-700 dark:text-slate-200 cursor-pointer whitespace-nowrap"
              >
                Simpan & Tes Server
              </button>
            </div>
            <div className="flex flex-col sm:flex-row gap-2">
              <input
                type="url"
                value={serverUrlInput}
                onChange={(e) => setServerUrlInput(e.target.value)}
                placeholder={isNativeApp() ? DEFAULT_APK_BACKEND_URL : 'Kosongkan untuk default web'}
                className="flex-1 min-w-0 px-3 py-2 rounded-xl border border-slate-200 dark:border-slate-700 bg-white dark:bg-[#080c14] text-xs font-mono text-slate-900 dark:text-slate-100 placeholder:text-slate-400 focus:outline-none focus:ring-2 focus:ring-sky-500/40"
              />
              {serverUrlInput && (
                <button
                  type="button"
                  onClick={() => {
                    setSavedServerUrl('');
                    setServerUrlInput('');
                    setServerTest({ status: 'idle' });
                  }}
                  className="px-3 py-2 rounded-xl border border-slate-200 dark:border-slate-700 text-xs text-slate-500 hover:text-slate-900 dark:hover:text-white cursor-pointer whitespace-nowrap"
                >
                  Reset
                </button>
              )}
            </div>
            {serverTest.status !== 'idle' && (
              <p
                className={`text-[11px] flex items-center gap-1.5 ${
                  serverTest.status === 'ok'
                    ? 'text-emerald-600 dark:text-emerald-400'
                    : serverTest.status === 'error'
                    ? 'text-rose-600 dark:text-rose-400'
                    : 'text-slate-500'
                }`}
              >
                {serverTest.status === 'ok' && <CheckCircle2 className="w-3.5 h-3.5 shrink-0" />}
                {serverTest.status === 'error' && <AlertCircle className="w-3.5 h-3.5 shrink-0" />}
                {serverTest.status === 'testing' && <Loader2 className="w-3.5 h-3.5 shrink-0 animate-spin" />}
                <span>{serverTest.message}</span>
              </p>
            )}
          </section>
        </div>

        {/* Footer */}
        <div className="px-5 sm:px-6 py-4 border-t border-slate-200 dark:border-slate-800/90 flex flex-col sm:flex-row sm:items-center justify-between gap-3 shrink-0 bg-slate-50/70 dark:bg-[#080c14]">
          <div className="flex items-center gap-2 text-xs text-slate-500 dark:text-slate-400">
            <ShieldCheck className="w-4 h-4 text-emerald-600 dark:text-emerald-400 shrink-0" />
            <span>Tersimpan lokal di browser Anda dan hanya dipakai saat mengirim permintaan ke AI pilihan.</span>
          </div>
          <div className="flex items-center justify-end gap-2 shrink-0">
            <button
              type="button"
              onClick={handleSaveAndClose}
              className="px-5 py-2.5 rounded-xl bg-sky-600 hover:bg-sky-500 text-white text-sm font-medium transition-colors whitespace-nowrap shrink-0 cursor-pointer"
            >
              {savedNotice ? 'Tersimpan' : 'Selesai & Simpan'}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
