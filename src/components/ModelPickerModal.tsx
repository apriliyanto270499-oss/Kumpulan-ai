import React, { useEffect, useState } from 'react';
import { Check, Copy, ExternalLink, Info, KeyRound, Layers, Search, X } from 'lucide-react';
import {
  AI_PROVIDERS,
  ApiKeysState,
  ModelTarget,
  OPEN_SOURCE_UNCENSORED_REPOS,
  ProviderId,
  isProviderReady,
} from '../types';

interface ModelPickerModalProps {
  isOpen: boolean;
  onClose: () => void;
  currentProvider: ProviderId;
  currentModel: string;
  parallelMode: boolean;
  selectedTargets: ModelTarget[];
  apiKeys: ApiKeysState;
  hasServerGeminiKey: boolean;
  onSelectSingle: (provider: ProviderId, model: string) => void;
  onToggleParallelMode: (enabled: boolean) => void;
  onChangeTargets: (targets: ModelTarget[]) => void;
  onOpenApiKeys: (searchQuery?: string) => void;
  initialFilter?: PickerFilter;
}

export type PickerFilter = 'all' | 'ready' | 'free' | 'open' | 'custom';

export default function ModelPickerModal({
  isOpen,
  onClose,
  currentProvider,
  currentModel,
  parallelMode,
  selectedTargets,
  apiKeys,
  hasServerGeminiKey,
  onSelectSingle,
  onToggleParallelMode,
  onChangeTargets,
  onOpenApiKeys,
  initialFilter = 'all',
}: ModelPickerModalProps) {
  const [search, setSearch] = useState('');
  const [filter, setFilter] = useState<PickerFilter>(initialFilter);
  const [copiedCmd, setCopiedCmd] = useState<string | null>(null);

  useEffect(() => {
    if (isOpen) {
      setFilter(initialFilter);
    }
  }, [isOpen, initialFilter]);

  const handleCopyCommand = async (cmd: string) => {
    try {
      await navigator.clipboard.writeText(cmd);
      setCopiedCmd(cmd);
      setTimeout(() => setCopiedCmd((prev) => (prev === cmd ? null : prev)), 2000);
    } catch {
      // ignore clipboard errors
    }
  };

  if (!isOpen) return null;

  const isTargetSelected = (provider: ProviderId, model: string) =>
    selectedTargets.some((t) => t.provider === provider && t.model === model);

  const toggleTarget = (provider: ProviderId, model: string) => {
    const exists = isTargetSelected(provider, model);
    if (exists) {
      if (selectedTargets.length <= 1) return;
      onChangeTargets(selectedTargets.filter((t) => !(t.provider === provider && t.model === model)));
    } else {
      if (selectedTargets.length >= 3) {
        onChangeTargets([...selectedTargets.slice(1), { provider, model }]);
      } else {
        onChangeTargets([...selectedTargets, { provider, model }]);
      }
    }
  };

  const readyCount = AI_PROVIDERS.filter((p) =>
    isProviderReady(p.id, apiKeys, hasServerGeminiKey)
  ).length;
  const freeCount = AI_PROVIDERS.filter((p) => p.category === 'free').length;
  const openCount = AI_PROVIDERS.filter((p) => p.supportsUncensored).length;

  const q = search.trim().toLowerCase();
  const filteredProviders = AI_PROVIDERS.filter((provider) => {
    if (filter === 'free' && provider.category !== 'free') return false;
    if (filter === 'open' && !provider.supportsUncensored) return false;
    if (filter === 'custom' && provider.category !== 'custom') return false;
    if (filter === 'ready' && !isProviderReady(provider.id, apiKeys, hasServerGeminiKey)) {
      return false;
    }
    if (!q) return true;
    return (
      provider.name.toLowerCase().includes(q) ||
      provider.shortName.toLowerCase().includes(q) ||
      provider.description.toLowerCase().includes(q) ||
      provider.models.some(
        (m) => m.name.toLowerCase().includes(q) || m.id.toLowerCase().includes(q)
      )
    );
  }).sort((a, b) => {
    const aReady = isProviderReady(a.id, apiKeys, hasServerGeminiKey) ? 0 : 1;
    const bReady = isProviderReady(b.id, apiKeys, hasServerGeminiKey) ? 0 : 1;
    if (aReady !== bReady) return aReady - bReady;
    const aFree = a.category === 'free' ? 0 : 1;
    const bFree = b.category === 'free' ? 0 : 1;
    return aFree - bFree;
  });

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-6 bg-slate-950/70 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="model-picker-title"
      onClick={onClose}
    >
      <div
        className="w-full max-w-4xl max-h-[88vh] flex flex-col rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0b101c] text-slate-900 dark:text-slate-100 shadow-2xl overflow-hidden animate-rise"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="px-5 sm:px-6 py-4 border-b border-slate-200 dark:border-slate-800 flex items-start justify-between gap-4 shrink-0">
          <div>
            <h2 id="model-picker-title" className="text-lg font-semibold font-display tracking-tight">
              Pilih Model AI
            </h2>
            <p className="text-xs sm:text-sm text-slate-500 dark:text-slate-400 mt-0.5 tabular-nums">
              {readyCount} dari {AI_PROVIDERS.length} penyedia siap dipakai · AI yang sudah aktif otomatis tampil di paling atas.
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Tutup pemilih model"
            className="p-2 rounded-xl text-slate-500 hover:text-slate-900 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors cursor-pointer shrink-0"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Mode Switcher + Search + Filters */}
        <div className="px-5 sm:px-6 py-3 border-b border-slate-200/80 dark:border-slate-800/70 bg-slate-50/70 dark:bg-[#080c14] space-y-2.5 shrink-0">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-1 p-1 rounded-xl bg-slate-200/70 dark:bg-slate-900">
              <button
                type="button"
                onClick={() => onToggleParallelMode(false)}
                className={`px-3.5 py-1.5 rounded-lg text-xs font-medium transition-all whitespace-nowrap cursor-pointer ${
                  !parallelMode
                    ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-white shadow-sm'
                    : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                }`}
              >
                Satu AI
              </button>
              <button
                type="button"
                onClick={() => onToggleParallelMode(true)}
                className={`inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg text-xs font-medium transition-all whitespace-nowrap cursor-pointer ${
                  parallelMode
                    ? 'bg-sky-600 text-white shadow-sm'
                    : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                }`}
              >
                <Layers className="w-3.5 h-3.5" />
                <span>Mode Paralel ({selectedTargets.length}/3)</span>
              </button>
            </div>

            <button
              type="button"
              onClick={() => {
                onClose();
                onOpenApiKeys();
              }}
              className="inline-flex items-center gap-1.5 text-xs font-medium text-sky-600 dark:text-sky-400 hover:underline cursor-pointer whitespace-nowrap"
            >
              <KeyRound className="w-3.5 h-3.5" />
              <span>Kelola Semua Kunci API</span>
            </button>
          </div>

          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2.5">
            <div className="flex items-center gap-1 p-1 rounded-xl bg-slate-200/70 dark:bg-slate-900 overflow-x-auto">
              {(
                [
                  { id: 'all', label: `Semua (${AI_PROVIDERS.length})` },
                  { id: 'ready', label: `Siap (${readyCount})` },
                  { id: 'free', label: `Gratis (${freeCount})` },
                  { id: 'open', label: `Terbuka / Uncensored (${openCount})` },
                  { id: 'custom', label: 'Lokal' },
                ] as const
              ).map((tab) => (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setFilter(tab.id)}
                  className={`px-3 py-1 rounded-lg text-xs font-medium transition-all whitespace-nowrap shrink-0 cursor-pointer tabular-nums ${
                    filter === tab.id
                      ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-white shadow-sm'
                      : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>

            <div className="flex items-center gap-2 px-3 py-1.5 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-950/70 focus-within:border-sky-500 sm:w-64 transition-colors">
              <Search className="w-3.5 h-3.5 text-slate-400 shrink-0" />
              <input
                type="text"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Cari AI atau model..."
                className="w-full bg-transparent text-xs outline-none placeholder:text-slate-400 dark:placeholder:text-slate-500"
              />
            </div>
          </div>
        </div>

        {/* Honest Open-Weights / Uncensored Mode + Verified GitHub Directory */}
        {filter === 'open' && (
          <div className="px-5 sm:px-6 py-3.5 border-b border-slate-200 dark:border-slate-800 bg-slate-50/90 dark:bg-slate-900/50 space-y-3 shrink-0 max-h-60 overflow-y-auto">
            <div className="flex items-start gap-2.5 text-xs text-slate-600 dark:text-slate-300 leading-relaxed">
              <Info className="w-4 h-4 text-sky-600 dark:text-sky-400 shrink-0 mt-0.5" />
              <p>
                <strong className="font-semibold text-slate-900 dark:text-white">
                  Kenapa tidak bisa untuk semua AI komersial?
                </strong>{' '}
                Penyedia seperti Gemini, GPT, dan Claude menerapkan filter keamanan langsung di server mereka, sehingga tidak bisa dihapus lewat prompt atau aplikasi. Mode uncensored sejati di ekosistem open-source bekerja pada <strong>bobot model terbuka (open-weights)</strong> lewat <strong>Venice AI</strong>, <strong>Dolphin (OpenRouter)</strong>, atau dijalankan lokal memakai proyek GitHub di bawah ini:
              </p>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-2">
              {OPEN_SOURCE_UNCENSORED_REPOS.map((repo) => (
                <div
                  key={repo.url}
                  className="p-2.5 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0b101c] flex flex-col justify-between gap-2 text-xs"
                >
                  <div className="space-y-0.5">
                    <a
                      href={repo.url}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="inline-flex items-center gap-1 font-semibold text-slate-900 dark:text-white hover:text-sky-600 dark:hover:text-sky-400 transition-colors"
                    >
                      <span>{repo.name}</span>
                      <ExternalLink className="w-3 h-3 shrink-0 opacity-70" />
                    </a>
                    <div className="text-[11px] font-mono text-slate-400 truncate">
                      {repo.author}
                    </div>
                    <p className="text-[11px] text-slate-600 dark:text-slate-400 leading-snug">
                      {repo.summary}
                    </p>
                  </div>

                  {repo.command && (
                    <button
                      type="button"
                      onClick={() => handleCopyCommand(repo.command!)}
                      className="flex items-center justify-between gap-1.5 px-2 py-1 rounded-lg bg-slate-100 dark:bg-slate-900 font-mono text-[10px] text-slate-700 dark:text-slate-300 hover:bg-sky-500/10 hover:text-sky-600 dark:hover:text-sky-400 transition-colors cursor-pointer"
                      title="Salin perintah Ollama"
                    >
                      <span className="truncate">{repo.command}</span>
                      {copiedCmd === repo.command ? (
                        <Check className="w-3 h-3 text-emerald-500 shrink-0" />
                      ) : (
                        <Copy className="w-3 h-3 shrink-0 opacity-70" />
                      )}
                    </button>
                  )}
                </div>
              ))}
            </div>
          </div>
        )}

        {/* Helpful hint when only 0–1 provider is ready */}
        {readyCount <= 1 && filter === 'all' && !q && (
          <div className="px-5 sm:px-6 py-2.5 border-b border-sky-500/20 bg-sky-50/70 dark:bg-sky-950/25 flex flex-wrap items-center justify-between gap-2 text-xs text-slate-700 dark:text-slate-300 shrink-0">
            <span>
              Ingin membandingkan lebih banyak AI gratis? Tambah kunci gratis dari OpenRouter, Groq, Cerebras, atau NVIDIA NIM.
            </span>
            <button
              type="button"
              onClick={() => {
                onClose();
                onOpenApiKeys('OpenRouter');
              }}
              className="font-medium text-sky-700 dark:text-sky-400 hover:underline whitespace-nowrap cursor-pointer"
            >
              Pasang kunci gratis →
            </button>
          </div>
        )}

        {/* Provider & Model List */}
        <div className="flex-1 overflow-y-auto p-5 sm:p-6 space-y-6">
          {filteredProviders.map((provider) => {
            const ready = isProviderReady(provider.id, apiKeys, hasServerGeminiKey);
            return (
              <div key={provider.id} className="space-y-2.5">
                <div className="flex items-center justify-between gap-2">
                  <div className="flex items-baseline gap-2 min-w-0">
                    <h3 className="text-sm font-semibold font-display text-slate-900 dark:text-white truncate">
                      {provider.name}
                    </h3>
                    <span className="text-xs text-slate-400" aria-hidden="true">·</span>
                    <span
                      className={`text-xs whitespace-nowrap font-medium ${
                        ready
                          ? 'text-emerald-600 dark:text-emerald-400'
                          : 'text-amber-600 dark:text-amber-400'
                      }`}
                    >
                      {ready ? 'Siap dipakai' : 'Perlu kunci'}
                    </span>
                    <span className="hidden md:inline text-xs text-slate-400" aria-hidden="true">·</span>
                    <span className="hidden md:inline text-xs text-slate-500 dark:text-slate-400 truncate">
                      {provider.tierLabel}
                    </span>
                  </div>

                  {!ready && (
                    <button
                      type="button"
                      onClick={() => {
                        onClose();
                        onOpenApiKeys(provider.shortName);
                      }}
                      className="inline-flex items-center gap-1 text-xs font-medium text-sky-600 dark:text-sky-400 hover:underline whitespace-nowrap shrink-0 cursor-pointer"
                    >
                      <KeyRound className="w-3 h-3" />
                      <span>Pasang kunci</span>
                    </button>
                  )}
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                  {provider.models.map((m) => {
                    const effectiveModelId =
                      provider.id === 'custom' ? apiKeys.customModel || m.id : m.id;
                    const displayTitle =
                      provider.id === 'custom' && apiKeys.customModel
                        ? apiKeys.customModel
                        : m.name;

                    const active = parallelMode
                      ? isTargetSelected(provider.id, effectiveModelId)
                      : currentProvider === provider.id &&
                        (provider.id === 'custom' || currentModel === effectiveModelId);

                    const capParts: string[] = [];
                    if (m.supportsVision) capParts.push('Foto');
                    if (m.supportsFiles) capParts.push('Dokumen');

                    return (
                      <button
                        key={m.id}
                        type="button"
                        onClick={() => {
                          if (parallelMode) {
                            toggleTarget(provider.id, effectiveModelId);
                          } else {
                            onSelectSingle(provider.id, effectiveModelId);
                            onClose();
                          }
                        }}
                        className={`card-horizon text-left p-3.5 rounded-xl border transition-all cursor-pointer flex flex-col gap-1 ${
                          active
                            ? 'border-sky-500 bg-sky-50/75 dark:bg-sky-950/30 text-slate-900 dark:text-white'
                            : ready
                            ? 'border-slate-200 dark:border-slate-800 hover:border-sky-400/60 bg-white dark:bg-slate-900/50'
                            : 'border-slate-200/75 dark:border-slate-800/70 hover:border-slate-300 dark:hover:border-slate-700 bg-slate-50/60 dark:bg-slate-950/40 opacity-85 hover:opacity-100'
                        }`}
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-sm font-semibold truncate">{displayTitle}</span>
                          {active && <Check className="w-4 h-4 text-sky-600 dark:text-sky-400 shrink-0" />}
                        </div>
                        <p className="text-xs text-slate-500 dark:text-slate-400 leading-snug">
                          {m.desc}
                        </p>
                        <span className="text-[11px] text-slate-500 dark:text-slate-400 pt-0.5">
                          Dukungan: {capParts.length > 0 ? capParts.join(' · ') : 'Teks & Kode'}
                          {m.isOpenWeightsUncensored ? ' · Open-weights minim filter' : ''}
                        </span>
                      </button>
                    );
                  })}
                </div>
              </div>
            );
          })}

          {filteredProviders.length === 0 && (
            <div className="py-12 text-center space-y-2">
              <p className="text-sm text-slate-600 dark:text-slate-400">
                Tidak ada AI yang cocok dengan pencarian Anda.
              </p>
              <button
                type="button"
                onClick={() => {
                  setSearch('');
                  setFilter('all');
                }}
                className="text-xs font-medium text-sky-600 dark:text-sky-400 hover:underline cursor-pointer"
              >
                Tampilkan semua AI
              </button>
            </div>
          )}
        </div>

        {/* Footer for Parallel Mode */}
        {parallelMode && (
          <div className="px-5 sm:px-6 py-4 border-t border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-[#080c14] flex items-center justify-between gap-3 shrink-0">
            <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
              {selectedTargets.length} dari 3 AI dipilih untuk dibandingkan bersamaan
            </span>
            <button
              type="button"
              onClick={onClose}
              className="px-5 py-2 rounded-xl bg-sky-600 hover:bg-sky-500 text-white text-sm font-medium transition-colors whitespace-nowrap cursor-pointer"
            >
              Gunakan Mode Paralel
            </button>
          </div>
        )}
      </div>
    </div>
  );
}
