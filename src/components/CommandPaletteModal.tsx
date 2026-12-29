import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  BookOpen,
  Film,
  Image as ImageIcon,
  KeyRound,
  MessageSquare,
  Moon,
  Plus,
  Search,
  SlidersHorizontal,
  Sun,
  Volume2,
  X,
} from 'lucide-react';
import {
  AI_PROVIDERS,
  ApiKeysState,
  AppView,
  ChatSession,
  ProviderId,
  isProviderReady,
} from '../types';

interface CommandPaletteModalProps {
  isOpen: boolean;
  onClose: () => void;
  sessions: ChatSession[];
  apiKeys: ApiKeysState;
  hasServerGeminiKey: boolean;
  darkMode: boolean;
  onToggleDarkMode: () => void;
  onSwitchView: (view: AppView) => void;
  onNewChat: () => void;
  onSelectSession: (id: string) => void;
  onSelectProvider: (provider: ProviderId, model: string) => void;
  onOpenApiKeys: () => void;
  onOpenTemplates: () => void;
  onOpenProfile: () => void;
}

interface PaletteItem {
  id: string;
  group: string;
  label: string;
  sub?: string;
  Icon: React.ComponentType<{ className?: string }>;
  onSelect: () => void;
}

export default function CommandPaletteModal({
  isOpen,
  onClose,
  sessions,
  apiKeys,
  hasServerGeminiKey,
  darkMode,
  onToggleDarkMode,
  onSwitchView,
  onNewChat,
  onSelectSession,
  onSelectProvider,
  onOpenApiKeys,
  onOpenTemplates,
  onOpenProfile,
}: CommandPaletteModalProps) {
  const [query, setQuery] = useState('');
  const inputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (isOpen) {
      setQuery('');
      setTimeout(() => inputRef.current?.focus(), 20);
    }
  }, [isOpen]);

  const items = useMemo<PaletteItem[]>(() => {
    const base: PaletteItem[] = [
      {
        id: 'new-chat',
        group: 'Aksi Cepat',
        label: 'Obrolan Baru',
        sub: 'Mulai sesi chat baru',
        Icon: Plus,
        onSelect: onNewChat,
      },
      {
        id: 'view-chat',
        group: 'Ruang Kerja',
        label: 'Ruang Chat AI',
        sub: 'Tanya jawab, analisis file & foto',
        Icon: MessageSquare,
        onSelect: () => onSwitchView('chat'),
      },
      {
        id: 'view-image',
        group: 'Ruang Kerja',
        label: 'Studio Gambar AI',
        sub: 'FLUX.1 & Stable Diffusion XL',
        Icon: ImageIcon,
        onSelect: () => onSwitchView('image'),
      },
      {
        id: 'view-voice',
        group: 'Ruang Kerja',
        label: 'Studio Suara AI',
        sub: 'Teks ke suara & dialog podcast',
        Icon: Volume2,
        onSelect: () => onSwitchView('voice'),
      },
      {
        id: 'view-animation',
        group: 'Ruang Kerja',
        label: 'Studio Animasi & Video',
        sub: 'Animasi 60fps & model video AI',
        Icon: Film,
        onSelect: () => onSwitchView('animation'),
      },
      {
        id: 'open-keys',
        group: 'Pengaturan',
        label: 'Pusat Kunci API',
        sub: `Kelola ${AI_PROVIDERS.length} penyedia AI`,
        Icon: KeyRound,
        onSelect: onOpenApiKeys,
      },
      {
        id: 'open-templates',
        group: 'Aksi Cepat',
        label: 'Pustaka Template Prompt',
        sub: 'Perintah siap pakai untuk kerja & riset',
        Icon: BookOpen,
        onSelect: onOpenTemplates,
      },
      {
        id: 'open-profile',
        group: 'Pengaturan',
        label: 'Profil & Memori Pengguna',
        sub: 'Atur instruksi & preferensi pribadi',
        Icon: SlidersHorizontal,
        onSelect: onOpenProfile,
      },
      {
        id: 'toggle-theme',
        group: 'Pengaturan',
        label: darkMode ? 'Ganti ke Mode Terang' : 'Ganti ke Mode Gelap',
        Icon: darkMode ? Sun : Moon,
        onSelect: onToggleDarkMode,
      },
    ];

    const providerItems: PaletteItem[] = AI_PROVIDERS.map((p) => ({
      id: `prov_${p.id}`,
      group: 'Ganti AI',
      label: p.name,
      sub: `${isProviderReady(p.id, apiKeys, hasServerGeminiKey) ? 'Siap dipakai' : 'Perlu kunci'} · ${p.models[0].name}`,
      Icon: MessageSquare,
      onSelect: () => {
        onSwitchView('chat');
        onSelectProvider(p.id, p.models[0].id);
      },
    }));

    const sessionItems: PaletteItem[] = sessions.slice(0, 8).map((s) => ({
      id: `sess_${s.id}`,
      group: 'Riwayat Obrolan',
      label: s.title,
      sub: `${s.messages.length} pesan`,
      Icon: MessageSquare,
      onSelect: () => {
        onSwitchView('chat');
        onSelectSession(s.id);
      },
    }));

    return [...base, ...sessionItems, ...providerItems];
  }, [
    apiKeys,
    darkMode,
    hasServerGeminiKey,
    onNewChat,
    onOpenApiKeys,
    onOpenProfile,
    onOpenTemplates,
    onSelectProvider,
    onSelectSession,
    onSwitchView,
    onToggleDarkMode,
    sessions,
  ]);

  if (!isOpen) return null;

  const q = query.trim().toLowerCase();
  const filtered = q
    ? items.filter(
        (i) =>
          i.label.toLowerCase().includes(q) ||
          (i.sub || '').toLowerCase().includes(q) ||
          i.group.toLowerCase().includes(q)
      )
    : items.slice(0, 22);

  return (
    <div
      className="fixed inset-0 z-50 flex items-start justify-center pt-[12vh] p-3 sm:p-6 bg-slate-950/70 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-label="Pencarian cepat perintah"
      onClick={onClose}
    >
      <div
        className="w-full max-w-xl rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0b101c] text-slate-900 dark:text-slate-100 shadow-2xl overflow-hidden animate-rise"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center gap-3 px-4 py-3 border-b border-slate-200 dark:border-slate-800">
          <Search className="w-4 h-4 text-sky-600 dark:text-sky-400 shrink-0" />
          <input
            ref={inputRef}
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Escape') onClose();
              if (e.key === 'Enter' && filtered[0]) {
                filtered[0].onSelect();
                onClose();
              }
            }}
            placeholder="Ketik nama AI, studio, template, atau riwayat chat..."
            className="w-full bg-transparent text-sm outline-none placeholder:text-slate-400"
          />
          <button
            type="button"
            onClick={onClose}
            aria-label="Tutup"
            className="p-1 rounded-lg text-slate-400 hover:text-slate-700 dark:hover:text-white cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        <div className="max-h-[55vh] overflow-y-auto p-2 space-y-0.5">
          {filtered.length === 0 ? (
            <p className="text-xs text-slate-400 text-center py-8">Tidak ditemukan hasil yang cocok.</p>
          ) : (
            filtered.map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => {
                  item.onSelect();
                  onClose();
                }}
                className="w-full flex items-center justify-between gap-3 px-3 py-2.5 rounded-xl text-left hover:bg-sky-500/10 transition-colors cursor-pointer"
              >
                <div className="flex items-center gap-3 min-w-0">
                  <item.Icon className="w-4 h-4 text-sky-600 dark:text-sky-400 shrink-0" />
                  <div className="min-w-0">
                    <div className="text-xs sm:text-sm font-medium truncate text-slate-900 dark:text-white">
                      {item.label}
                    </div>
                    {item.sub && (
                      <div className="text-[11px] text-slate-500 dark:text-slate-400 truncate">
                        {item.sub}
                      </div>
                    )}
                  </div>
                </div>
                <span className="text-[10px] text-slate-400 shrink-0 whitespace-nowrap">
                  {item.group}
                </span>
              </button>
            ))
          )}
        </div>

        <div className="px-4 py-2 border-t border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-[#080c14] flex items-center justify-between text-[11px] text-slate-400">
          <span>Enter pilih · Esc tutup</span>
          <span className="font-mono">Ctrl + K</span>
        </div>
      </div>
    </div>
  );
}
