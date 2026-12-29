import React, { useState } from 'react';
import { Download, Monitor, RotateCcw, Smartphone, X } from 'lucide-react';

interface LivePreviewModalProps {
  isOpen: boolean;
  code: string;
  language: string;
  onClose: () => void;
}

export default function LivePreviewModal({
  isOpen,
  code,
  language,
  onClose,
}: LivePreviewModalProps) {
  const [viewport, setViewport] = useState<'desktop' | 'mobile'>('desktop');
  const [reloadKey, setReloadKey] = useState(0);

  if (!isOpen) return null;

  const isSvg = language.toLowerCase() === 'svg' || code.trim().startsWith('<svg');
  const srcDoc = isSvg
    ? `<!doctype html><html><body style="margin:0;min-height:100vh;display:flex;align-items:center;justify-content:center;background:#0f172a;padding:24px;box-sizing:border-box;">${code}</body></html>`
    : code.includes('<html') || code.includes('<!DOCTYPE') || code.includes('<!doctype')
    ? code
    : `<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><script src="https://cdn.tailwindcss.com"></script></head><body class="bg-white text-slate-900 p-6">${code}</body></html>`;

  const handleDownload = () => {
    const ext = isSvg ? 'svg' : 'html';
    const blob = new Blob([isSvg ? code : srcDoc], {
      type: isSvg ? 'image/svg+xml' : 'text/html',
    });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `kumpulan-ai-preview.${ext}`;
    a.click();
    URL.revokeObjectURL(url);
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-6 bg-slate-950/75 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-label="Pratinjau langsung kode"
      onClick={onClose}
    >
      <div
        className="w-full max-w-5xl h-[86vh] flex flex-col rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0b101c] text-slate-900 dark:text-slate-100 shadow-2xl overflow-hidden animate-rise"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="px-4 sm:px-5 py-3 border-b border-slate-200 dark:border-slate-800 flex flex-wrap items-center justify-between gap-2 shrink-0">
          <div className="flex items-center gap-2.5">
            <h2 className="text-sm font-semibold font-display">
              Pratinjau Langsung ({isSvg ? 'SVG' : 'HTML'})
            </h2>
          </div>

          <div className="flex items-center gap-1.5">
            <div className="flex items-center gap-0.5 p-0.5 rounded-lg bg-slate-200/70 dark:bg-slate-900">
              <button
                type="button"
                onClick={() => setViewport('desktop')}
                title="Tampilan desktop"
                className={`p-1.5 rounded-md cursor-pointer transition-colors ${
                  viewport === 'desktop'
                    ? 'bg-white dark:bg-slate-800 text-sky-600 dark:text-sky-400 shadow-sm'
                    : 'text-slate-500 hover:text-slate-900 dark:hover:text-white'
                }`}
              >
                <Monitor className="w-3.5 h-3.5" />
              </button>
              <button
                type="button"
                onClick={() => setViewport('mobile')}
                title="Tampilan HP"
                className={`p-1.5 rounded-md cursor-pointer transition-colors ${
                  viewport === 'mobile'
                    ? 'bg-white dark:bg-slate-800 text-sky-600 dark:text-sky-400 shadow-sm'
                    : 'text-slate-500 hover:text-slate-900 dark:hover:text-white'
                }`}
              >
                <Smartphone className="w-3.5 h-3.5" />
              </button>
            </div>

            <button
              type="button"
              onClick={() => setReloadKey((k) => k + 1)}
              title="Muat ulang pratinjau"
              className="p-1.5 rounded-lg border border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
            >
              <RotateCcw className="w-3.5 h-3.5" />
            </button>

            <button
              type="button"
              onClick={handleDownload}
              className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-sky-600 hover:bg-sky-500 text-white text-xs font-medium cursor-pointer whitespace-nowrap"
            >
              <Download className="w-3.5 h-3.5" />
              <span>Unduh</span>
            </button>

            <button
              type="button"
              onClick={onClose}
              aria-label="Tutup pratinjau"
              className="p-1.5 rounded-lg text-slate-500 hover:text-slate-900 dark:hover:text-white hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        </div>

        <div className="flex-1 bg-slate-100 dark:bg-[#05080f] p-3 sm:p-5 flex justify-center overflow-auto">
          <iframe
            key={reloadKey}
            title="Pratinjau Kode"
            srcDoc={srcDoc}
            sandbox="allow-scripts"
            className={`h-full bg-white rounded-xl border border-slate-300 dark:border-slate-700 shadow-lg transition-all ${
              viewport === 'mobile' ? 'w-[390px] max-w-full' : 'w-full'
            }`}
          />
        </div>
      </div>
    </div>
  );
}
