import React, { useState } from 'react';
import { BookOpen, Search, X } from 'lucide-react';
import { PROMPT_TEMPLATES, PromptTemplate } from '../types';

interface PromptTemplatesModalProps {
  isOpen: boolean;
  onClose: () => void;
  onSelectTemplate: (prompt: string) => void;
}

const CATEGORIES: ('Semua' | PromptTemplate['category'])[] = [
  'Semua',
  'Dokumen & Riset',
  'Coding',
  'Konten & Kreatif',
  'Produktivitas',
];

export default function PromptTemplatesModal({
  isOpen,
  onClose,
  onSelectTemplate,
}: PromptTemplatesModalProps) {
  const [category, setCategory] = useState<'Semua' | PromptTemplate['category']>('Semua');
  const [search, setSearch] = useState('');

  if (!isOpen) return null;

  const q = search.trim().toLowerCase();
  const filtered = PROMPT_TEMPLATES.filter((t) => {
    if (category !== 'Semua' && t.category !== category) return false;
    if (!q) return true;
    return (
      t.title.toLowerCase().includes(q) ||
      t.desc.toLowerCase().includes(q) ||
      t.prompt.toLowerCase().includes(q)
    );
  });

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-6 bg-slate-950/70 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="templates-modal-title"
      onClick={onClose}
    >
      <div
        className="w-full max-w-3xl max-h-[86vh] flex flex-col rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0b101c] text-slate-900 dark:text-slate-100 shadow-2xl overflow-hidden animate-rise"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-5 sm:px-6 py-4 border-b border-slate-200 dark:border-slate-800 flex items-start justify-between gap-4 shrink-0">
          <div className="space-y-0.5">
            <div className="flex items-center gap-2">
              <BookOpen className="w-4 h-4 text-sky-600 dark:text-sky-400" />
              <h2 id="templates-modal-title" className="text-lg font-semibold font-display tracking-tight">
                Pustaka Template Prompt
              </h2>
            </div>
            <p className="text-xs sm:text-sm text-slate-500 dark:text-slate-400">
              Pilih perintah siap pakai agar langsung mendapatkan hasil terbaik tanpa bingung menyusun kalimat.
            </p>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Tutup template prompt"
            className="p-2 rounded-xl text-slate-500 hover:text-slate-900 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors cursor-pointer shrink-0"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="px-5 sm:px-6 py-3 border-b border-slate-200/80 dark:border-slate-800/70 bg-slate-50/70 dark:bg-[#080c14] flex flex-col sm:flex-row sm:items-center justify-between gap-2.5 shrink-0">
          <div className="flex items-center gap-1 p-1 rounded-xl bg-slate-200/70 dark:bg-slate-900 overflow-x-auto">
            {CATEGORIES.map((cat) => (
              <button
                key={cat}
                type="button"
                onClick={() => setCategory(cat)}
                className={`px-3 py-1 rounded-lg text-xs font-medium transition-all whitespace-nowrap shrink-0 cursor-pointer ${
                  category === cat
                    ? 'bg-white dark:bg-slate-800 text-slate-900 dark:text-white shadow-sm'
                    : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                }`}
              >
                {cat}
              </button>
            ))}
          </div>

          <div className="flex items-center gap-2 px-3 py-1.5 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-950/70 sm:w-52">
            <Search className="w-3.5 h-3.5 text-slate-400 shrink-0" />
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Cari template..."
              className="w-full bg-transparent text-xs outline-none placeholder:text-slate-400"
            />
          </div>
        </div>

        <div className="flex-1 overflow-y-auto p-5 sm:p-6 grid grid-cols-1 sm:grid-cols-2 gap-3">
          {filtered.map((tpl) => (
            <button
              key={tpl.id}
              type="button"
              onClick={() => {
                onSelectTemplate(tpl.prompt);
                onClose();
              }}
              className="card-horizon text-left p-4 rounded-xl border border-slate-200 dark:border-slate-800 hover:border-sky-500/60 bg-white dark:bg-slate-900/50 transition-colors cursor-pointer flex flex-col gap-1.5"
            >
              <div className="text-[11px] font-medium text-sky-600 dark:text-sky-400">
                {tpl.category}
              </div>
              <h3 className="text-sm font-semibold font-display text-slate-900 dark:text-white">
                {tpl.title}
              </h3>
              <p className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
                {tpl.desc}
              </p>
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}
