import React, { useEffect, useState } from 'react';
import { SlidersHorizontal, User, X } from 'lucide-react';
import { SYSTEM_PRESETS, UserProfile } from '../types';

interface SystemPromptModalProps {
  isOpen: boolean;
  onClose: () => void;
  value: string;
  onChange: (value: string) => void;
  profile: UserProfile;
  onChangeProfile: (profile: UserProfile) => void;
  initialTab?: 'session' | 'profile';
}

export default function SystemPromptModal({
  isOpen,
  onClose,
  value,
  onChange,
  profile,
  onChangeProfile,
  initialTab = 'session',
}: SystemPromptModalProps) {
  const [tab, setTab] = useState<'session' | 'profile'>(initialTab);

  useEffect(() => {
    if (isOpen) setTab(initialTab);
  }, [isOpen, initialTab]);

  if (!isOpen) return null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/70 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="system-prompt-title"
      onClick={onClose}
    >
      <div
        className="w-full max-w-lg rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0b101c] text-slate-900 dark:text-slate-100 shadow-2xl overflow-hidden animate-rise"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-5 py-4 border-b border-slate-200 dark:border-slate-800 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            {tab === 'profile' ? (
              <User className="w-4 h-4 text-sky-600 dark:text-sky-400" />
            ) : (
              <SlidersHorizontal className="w-4 h-4 text-sky-600 dark:text-sky-400" />
            )}
            <h2 id="system-prompt-title" className="text-base font-semibold font-display">
              {tab === 'profile' ? 'Profil & Memori Pengguna' : 'Instruksi Sistem'}
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Tutup pengaturan"
            className="p-2 rounded-xl text-slate-500 hover:text-slate-900 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>

        {/* Segmented Tab Switcher */}
        <div className="px-5 pt-3">
          <div className="grid grid-cols-2 gap-1 p-1 rounded-xl bg-slate-100 dark:bg-slate-900">
            <button
              type="button"
              onClick={() => setTab('session')}
              className={`py-1.5 rounded-lg text-xs font-medium transition-all cursor-pointer ${
                tab === 'session'
                  ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-white shadow-sm'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
              }`}
            >
              Instruksi Sesi Ini
            </button>
            <button
              type="button"
              onClick={() => setTab('profile')}
              className={`py-1.5 rounded-lg text-xs font-medium transition-all cursor-pointer ${
                tab === 'profile'
                  ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-white shadow-sm'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
              }`}
            >
              Profil &amp; Memori Global
            </button>
          </div>
        </div>

        {tab === 'session' ? (
          <div className="p-5 space-y-4">
            <div className="space-y-2">
              <p className="text-xs font-medium text-slate-500 dark:text-slate-400">
                Preset cepat
              </p>
              <div className="flex flex-wrap gap-1.5">
                {SYSTEM_PRESETS.map((preset) => (
                  <button
                    key={preset.label}
                    type="button"
                    onClick={() => onChange(preset.prompt)}
                    className="px-3 py-1.5 rounded-lg text-xs font-medium border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-300 hover:border-sky-500 hover:text-sky-600 dark:hover:text-sky-400 transition-colors cursor-pointer whitespace-nowrap"
                  >
                    {preset.label}
                  </button>
                ))}
              </div>
            </div>

            <div className="space-y-1.5">
              <label
                htmlFor="system-instruction-textarea"
                className="block text-xs font-medium text-slate-600 dark:text-slate-400"
              >
                Atur gaya jawaban, peran, atau bahasa AI khusus untuk obrolan ini:
              </label>
              <textarea
                id="system-instruction-textarea"
                rows={5}
                value={value}
                onChange={(e) => onChange(e.target.value)}
                placeholder="Contoh: Jawab ringkas, gunakan Bahasa Indonesia yang santai dan berikan contoh praktis."
                className="w-full p-3.5 rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-950 text-sm outline-none focus:border-sky-500 resize-none leading-relaxed"
              />
            </div>
          </div>
        ) : (
          <div className="p-5 space-y-3">
            <p className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
              Semua AI di setiap obrolan akan mengingat profil ini secara otomatis sehingga Anda tidak perlu mengulang preferensi Anda.
            </p>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div className="space-y-1">
                <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                  Nama Panggilan
                </label>
                <input
                  type="text"
                  value={profile.name}
                  onChange={(e) => onChangeProfile({ ...profile, name: e.target.value })}
                  placeholder="Contoh: Andi"
                  className="w-full px-3 py-2 rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-950 text-sm outline-none focus:border-sky-500"
                />
              </div>
              <div className="space-y-1">
                <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                  Profesi / Peran
                </label>
                <input
                  type="text"
                  value={profile.role}
                  onChange={(e) => onChangeProfile({ ...profile, role: e.target.value })}
                  placeholder="Contoh: Desainer, Pelajar, Dev"
                  className="w-full px-3 py-2 rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-950 text-sm outline-none focus:border-sky-500"
                />
              </div>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div className="space-y-1">
                <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                  Bahasa Utama
                </label>
                <input
                  type="text"
                  value={profile.language}
                  onChange={(e) => onChangeProfile({ ...profile, language: e.target.value })}
                  placeholder="Bahasa Indonesia"
                  className="w-full px-3 py-2 rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-950 text-sm outline-none focus:border-sky-500"
                />
              </div>
              <div className="space-y-1">
                <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                  Gaya Jawaban
                </label>
                <input
                  type="text"
                  value={profile.tone}
                  onChange={(e) => onChangeProfile({ ...profile, tone: e.target.value })}
                  placeholder="Jelas, ringkas, dan praktis"
                  className="w-full px-3 py-2 rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-950 text-sm outline-none focus:border-sky-500"
                />
              </div>
            </div>
            <div className="space-y-1">
              <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                Catatan Memori Tambahan
              </label>
              <textarea
                rows={3}
                value={profile.extraNotes}
                onChange={(e) => onChangeProfile({ ...profile, extraNotes: e.target.value })}
                placeholder="Contoh: Selalu beri contoh kode TypeScript, atau jelaskan istilah teknis dengan bahasa sederhana."
                className="w-full p-3 rounded-xl border border-slate-200 dark:border-slate-700 bg-slate-50 dark:bg-slate-950 text-sm outline-none focus:border-sky-500 resize-none leading-relaxed"
              />
            </div>
          </div>
        )}

        <div className="px-5 py-3.5 border-t border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-[#080c14] flex justify-end">
          <button
            type="button"
            onClick={onClose}
            className="px-5 py-2 rounded-xl bg-sky-600 hover:bg-sky-500 text-white text-sm font-medium transition-colors cursor-pointer"
          >
            Simpan
          </button>
        </div>
      </div>
    </div>
  );
}
