import React from 'react';
import {
  Film,
  KeyRound,
  Layers,
  Paperclip,
  Volume2,
  X,
} from 'lucide-react';

import type { AppView } from '../types';

interface QuickGuideModalProps {
  isOpen: boolean;
  onClose: () => void;
  onOpenApiKeys: () => void;
  onOpenModelPicker: () => void;
  onSwitchView: (view: AppView) => void;
}

export default function QuickGuideModal({
  isOpen,
  onClose,
  onOpenApiKeys,
  onOpenModelPicker,
  onSwitchView,
}: QuickGuideModalProps) {
  if (!isOpen) return null;

  const steps = [
    {
      num: '01',
      title: 'Mulai Langsung atau Tambah AI Gratis',
      desc: 'Gemini langsung siap dipakai tanpa pengaturan. Ingin memakai OpenRouter Gratis, Groq, DeepSeek, atau 20+ AI lainnya? Tempel kunci API di Pusat Kunci API lalu klik Tes Koneksi.',
      Icon: KeyRound,
      actionLabel: 'Buka Kunci API',
      onAction: () => {
        onClose();
        onOpenApiKeys();
      },
    },
    {
      num: '02',
      title: 'Bandingkan Jawaban 3 AI Sekaligus',
      desc: 'Klik tombol "Mode Paralel" di kotak pesan atau di pemilih model. Satu pertanyaan Anda akan dijawab berdampingan oleh hingga 3 AI berbeda secara bersamaan.',
      Icon: Layers,
      actionLabel: 'Pilih Model AI',
      onAction: () => {
        onClose();
        onOpenModelPicker();
      },
    },
    {
      num: '03',
      title: 'Analisis Foto, PDF, dan Dokumen',
      desc: 'Klik "Foto" atau "Kirim File", tempel screenshot langsung dengan Ctrl+V, atau seret file ke layar. Mendukung PDF, CSV, JSON, kode program, teks, audio, dan video hingga 15 MB.',
      Icon: Paperclip,
      actionLabel: 'Kembali ke Chat',
      onAction: () => {
        onClose();
        onSwitchView('chat');
      },
    },
    {
      num: '04',
      title: 'Buat Gambar, Animasi & Suara',
      desc: 'Gunakan menu "Gambar" untuk membuat visual AI open-source (FLUX/SDXL), "Animasi" untuk animasi 60fps (.WEBM / .HTML) atau video AI, dan "Suara" untuk mengubah naskah menjadi suara alami atau dialog podcast.',
      Icon: Film,
      actionLabel: 'Buka Studio Animasi',
      onAction: () => {
        onClose();
        onSwitchView('animation');
      },
    },
  ];

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-6 bg-slate-950/70 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="quick-guide-title"
      onClick={onClose}
    >
      <div
        className="w-full max-w-2xl max-h-[88vh] flex flex-col rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0b101c] text-slate-900 dark:text-slate-100 shadow-2xl overflow-hidden animate-rise"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-5 sm:px-6 py-4 border-b border-slate-200 dark:border-slate-800 flex items-start justify-between gap-4 shrink-0">
          <div>
            <h2 id="quick-guide-title" className="text-lg font-semibold font-display tracking-tight">
              Panduan Cepat Kumpulan AI
            </h2>
            <p className="text-xs sm:text-sm text-slate-500 dark:text-slate-400 mt-0.5">
              Empat langkah sederhana agar Anda langsung nyaman memakai semua fitur.
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Tutup panduan"
            className="p-2 rounded-xl text-slate-500 hover:text-slate-900 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors cursor-pointer shrink-0"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="flex-1 overflow-y-auto p-5 sm:p-6 divide-y divide-slate-200/80 dark:divide-slate-800/80">
          {steps.map(({ num, title, desc, Icon, actionLabel, onAction }) => (
            <div key={num} className="py-4 first:pt-0 last:pb-0 flex items-start gap-4">
              <div className="w-10 h-10 rounded-xl bg-sky-500/10 dark:bg-sky-500/15 flex items-center justify-center shrink-0 text-sky-600 dark:text-sky-400">
                <Icon className="w-5 h-5" />
              </div>
              <div className="flex-1 min-w-0 space-y-1.5">
                <div className="flex flex-wrap items-baseline justify-between gap-2">
                  <h3 className="text-sm font-semibold font-display text-slate-900 dark:text-white">
                    <span className="font-mono text-sky-600 dark:text-sky-400 mr-2 tabular-nums">
                      {num}.
                    </span>
                    {title}
                  </h3>
                </div>
                <p className="text-xs sm:text-[13px] leading-relaxed text-slate-600 dark:text-slate-400">
                  {desc}
                </p>
                <div className="pt-1">
                  <button
                    type="button"
                    onClick={onAction}
                    className="text-xs font-medium text-sky-600 dark:text-sky-400 hover:underline cursor-pointer"
                  >
                    {actionLabel} →
                  </button>
                </div>
              </div>
            </div>
          ))}

          <div className="pt-4 flex items-center justify-between gap-3 flex-wrap">
            <div className="flex items-center gap-2 text-xs text-slate-500 dark:text-slate-400">
              <Volume2 className="w-4 h-4 text-sky-600 dark:text-sky-400 shrink-0" />
              <span>Tips: Tekan Enter untuk kirim pesan, Shift + Enter untuk baris baru.</span>
            </div>
          </div>
        </div>

        <div className="px-5 sm:px-6 py-3.5 border-t border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-[#080c14] flex items-center justify-end gap-2 shrink-0">
          <button
            type="button"
            onClick={() => {
              onClose();
              onSwitchView('voice');
            }}
            className="px-4 py-2 rounded-xl border border-slate-200 dark:border-slate-700 text-xs font-medium text-slate-700 dark:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors cursor-pointer whitespace-nowrap"
          >
            Coba Studio Suara
          </button>
          <button
            type="button"
            onClick={onClose}
            className="px-5 py-2 rounded-xl bg-sky-600 hover:bg-sky-500 text-white text-xs font-medium transition-colors cursor-pointer whitespace-nowrap"
          >
            Mengerti
          </button>
        </div>
      </div>
    </div>
  );
}
