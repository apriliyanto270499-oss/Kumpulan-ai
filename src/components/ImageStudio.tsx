import React, { useEffect, useState } from 'react';
import {
  AlertCircle,
  Download,
  ExternalLink,
  Image as ImageIcon,
  KeyRound,
  Loader2,
  MessageSquare,
  Sparkles,
  Trash2,
} from 'lucide-react';
import { ApiKeysState, OPEN_SOURCE_IMAGE_MODELS } from '../types';
import { apiUrl } from '../lib/api';

interface ImageStudioProps {
  apiKeys: ApiKeysState;
  onOpenApiKeys: (searchQuery?: string) => void;
  onSendImageToChat?: (imageBase64: string, mimeType: string, prompt: string) => void;
}

interface GeneratedImageItem {
  id: string;
  prompt: string;
  model: string;
  mimeType: string;
  data: string;
  width: number;
  height: number;
  createdAt: number;
}

type ImageEngine = 'gemini' | 'huggingface';

const ASPECT_OPTIONS = [
  { id: '1:1', label: '1:1 Persegi', width: 1024, height: 1024 },
  { id: '16:9', label: '16:9 Lanskap', width: 1024, height: 576 },
  { id: '9:16', label: '9:16 Potret', width: 576, height: 1024 },
  { id: '4:3', label: '4:3 Klasik', width: 1024, height: 768 },
] as const;

const STYLE_MODIFIERS = [
  { label: 'Bebas', suffix: '' },
  { label: 'Fotorealistik', suffix: ', photorealistic, natural studio lighting, crisp focus, high detail' },
  { label: 'Futuristik', suffix: ', sleek futuristic architectural design, clean lighting, cinematic composition' },
  { label: 'Ilustrasi Digital', suffix: ', modern digital illustration, rich color harmony, clean linework' },
  { label: 'Minimalis 3D', suffix: ', minimalist 3D render, soft diffused light, smooth matte materials' },
];

const PROMPT_IDEAS = [
  {
    label: 'Perpustakaan Masa Depan',
    prompt: 'Arsitektur perpustakaan masa depan dengan cahaya matahari pagi menembus kaca melengkung, tenang, bersih, dan hangat',
  },
  {
    label: 'Kopi Minimalis',
    prompt: 'Foto produk cangkir keramik espresso di atas meja batu travertine dengan bayangan pagi lembut, estetik editorial',
  },
  {
    label: 'Pulau Melayang 3D',
    prompt: 'Pulau tropis mini melayang di langit biru dengan air terjun kecil dan pohon pinus, render 3D isometrik halus',
  },
  {
    label: 'Kota Cyber Hujan',
    prompt: 'Jalanan kota neon futuristik setelah hujan di malam hari, pantulan cahaya biru dan oranye di aspal basah',
  },
];

const GALLERY_STORAGE_KEY = 'kumpulan_ai_image_gallery_v1';

export default function ImageStudio({
  apiKeys,
  onOpenApiKeys,
  onSendImageToChat,
}: ImageStudioProps) {
  const hasHfToken = Boolean(apiKeys.huggingface.trim());
  const [engine, setEngine] = useState<ImageEngine>(() => (hasHfToken ? 'huggingface' : 'gemini'));
  const [prompt, setPrompt] = useState('');
  const [hfModel, setHfModel] = useState<string>(OPEN_SOURCE_IMAGE_MODELS[0].id);
  const [aspectId, setAspectId] = useState<string>('1:1');
  const [styleSuffix, setStyleSuffix] = useState<string>('');
  const [isGenerating, setIsGenerating] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [gallery, setGallery] = useState<GeneratedImageItem[]>(() => {
    try {
      const saved = localStorage.getItem(GALLERY_STORAGE_KEY);
      if (saved) {
        const parsed = JSON.parse(saved);
        if (Array.isArray(parsed)) return parsed.slice(0, 6);
      }
    } catch {
      // ignore
    }
    return [];
  });

  useEffect(() => {
    try {
      localStorage.setItem(GALLERY_STORAGE_KEY, JSON.stringify(gallery.slice(0, 6)));
    } catch {
      // ignore quota exceeded for large base64 images
    }
  }, [gallery]);

  const activeAspect = ASPECT_OPTIONS.find((a) => a.id === aspectId) || ASPECT_OPTIONS[0];
  const activeImage = gallery[0] || null;
  const effectiveModel = engine === 'gemini' ? 'gemini-3.1-flash-lite-image' : hfModel;

  const handleGenerate = async (overrideEngine?: ImageEngine) => {
    const clean = prompt.trim();
    if (!clean || isGenerating) return;
    const chosenEngine = overrideEngine || engine;
    const chosenModel = chosenEngine === 'gemini' ? 'gemini-3.1-flash-lite-image' : hfModel;

    setError(null);
    setIsGenerating(true);

    try {
      const fullPrompt = `${clean}${styleSuffix}`;
      const res = await fetch(apiUrl('/api/generate-image'), {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          ...(apiKeys.gemini.trim() ? { 'x-gemini-key': apiKeys.gemini.trim() } : {}),
          ...(apiKeys.huggingface.trim() ? { 'x-hf-token': apiKeys.huggingface.trim() } : {}),
        },
        body: JSON.stringify({
          model: chosenModel,
          prompt: fullPrompt,
          width: activeAspect.width,
          height: activeAspect.height,
          aspectRatio: activeAspect.id,
        }),
      });

      const data = await res.json().catch(() => ({ error: `HTTP ${res.status}` }));
      if (!res.ok || !data?.imageBase64) {
        throw new Error(data?.error || 'Gagal membuat gambar.');
      }

      const item: GeneratedImageItem = {
        id: `img_${Date.now()}`,
        prompt: clean,
        model: data.model || chosenModel,
        mimeType: data.mimeType || 'image/png',
        data: data.imageBase64,
        width: activeAspect.width,
        height: activeAspect.height,
        createdAt: Date.now(),
      };
      setGallery((prev) => [item, ...prev].slice(0, 8));
    } catch (err: any) {
      setError(err?.message || 'Gagal menghubungi server gambar.');
    } finally {
      setIsGenerating(false);
    }
  };

  const handleDownload = (item: GeneratedImageItem) => {
    const ext = item.mimeType.includes('jpeg') || item.mimeType.includes('jpg')
      ? 'jpg'
      : item.mimeType.includes('webp')
      ? 'webp'
      : 'png';
    const link = document.createElement('a');
    link.href = `data:${item.mimeType};base64,${item.data}`;
    link.download = `kumpulan-ai-${item.id}.${ext}`;
    link.click();
  };

  return (
    <div className="flex-1 overflow-y-auto px-4 sm:px-6 py-6">
      <div className="max-w-5xl mx-auto space-y-6 animate-rise">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div className="space-y-1">
            <h1 className="text-2xl sm:text-3xl font-semibold font-display tracking-tight text-slate-950 dark:text-white">
              Studio Gambar AI
            </h1>
            <p className="text-xs sm:text-sm text-slate-600 dark:text-slate-400">
              Buat gambar resolusi tinggi dari teks dengan Gemini Image bawaan atau FLUX.1 &amp; SDXL via Hugging Face Inference Providers.
            </p>
          </div>
          {engine === 'huggingface' && !hasHfToken && (
            <button
              type="button"
              onClick={() => onOpenApiKeys('Hugging Face')}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-amber-600 hover:bg-amber-500 text-white text-xs font-medium transition-colors cursor-pointer whitespace-nowrap"
            >
              <KeyRound className="w-3.5 h-3.5" />
              <span>Pasang Token Hugging Face</span>
            </button>
          )}
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
          {/* Controls */}
          <div className="lg:col-span-5 space-y-4 p-5 rounded-2xl border border-slate-200 dark:border-slate-800 panel-surface">
            {/* Engine Switcher */}
            <div className="space-y-1.5">
              <span className="block text-xs font-medium text-slate-700 dark:text-slate-300">
                Mesin Pembuat Gambar
              </span>
              <div className="grid grid-cols-2 gap-1 p-1 rounded-xl bg-slate-100 dark:bg-slate-950">
                <button
                  type="button"
                  onClick={() => {
                    setEngine('gemini');
                    setError(null);
                  }}
                  className={`px-3 py-2 rounded-lg text-xs font-medium transition-all cursor-pointer flex items-center justify-center gap-1.5 ${
                    engine === 'gemini'
                      ? 'bg-white dark:bg-slate-800 text-slate-950 dark:text-white shadow-sm'
                      : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                  }`}
                >
                  <Sparkles className="w-3.5 h-3.5 text-sky-500" />
                  <span>Gemini Image</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setEngine('huggingface');
                    setError(null);
                  }}
                  className={`px-3 py-2 rounded-lg text-xs font-medium transition-all cursor-pointer flex items-center justify-center gap-1.5 ${
                    engine === 'huggingface'
                      ? 'bg-white dark:bg-slate-800 text-slate-950 dark:text-white shadow-sm'
                      : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                  }`}
                >
                  <ImageIcon className="w-3.5 h-3.5 text-indigo-500" />
                  <span>HF Open-Source</span>
                </button>
              </div>
            </div>

            <div className="space-y-1.5">
              <div className="flex items-center justify-between gap-2">
                <label htmlFor="img-prompt" className="block text-xs font-medium text-slate-700 dark:text-slate-300">
                  Deskripsi Gambar
                </label>
                <span className="text-[11px] text-slate-400 tabular-nums">{prompt.length} karakter</span>
              </div>
              <textarea
                id="img-prompt"
                rows={4}
                value={prompt}
                onChange={(e) => setPrompt(e.target.value)}
                placeholder="Contoh: Arsitektur perpustakaan masa depan dengan cahaya matahari pagi menembus kaca melengkung..."
                className="w-full p-3 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-white dark:bg-slate-950/80 text-sm outline-none focus:border-sky-500 resize-none leading-relaxed"
              />
              <div className="flex flex-wrap gap-1.5 pt-0.5">
                {PROMPT_IDEAS.map((idea) => (
                  <button
                    key={idea.label}
                    type="button"
                    onClick={() => setPrompt(idea.prompt)}
                    className="px-2.5 py-1 rounded-lg text-[11px] border border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-300 hover:border-sky-500/60 hover:text-sky-600 dark:hover:text-sky-400 transition-colors cursor-pointer"
                  >
                    + {idea.label}
                  </button>
                ))}
              </div>
            </div>

            {engine === 'huggingface' ? (
              <div className="space-y-1.5">
                <span className="block text-xs font-medium text-slate-700 dark:text-slate-300">
                  Model Open-Source (Router HF)
                </span>
                <div className="grid grid-cols-1 gap-1.5">
                  {OPEN_SOURCE_IMAGE_MODELS.map((m) => (
                    <button
                      key={m.id}
                      type="button"
                      onClick={() => setHfModel(m.id)}
                      className={`text-left px-3 py-2.5 rounded-xl border text-xs transition-colors cursor-pointer ${
                        hfModel === m.id
                          ? 'border-sky-500 bg-sky-500/10 text-slate-950 dark:text-white'
                          : 'border-slate-200 dark:border-slate-800 hover:border-slate-300 dark:hover:border-slate-700 text-slate-600 dark:text-slate-400'
                      }`}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-semibold text-slate-900 dark:text-white">{m.name}</span>
                        <span className="text-[11px] opacity-75">{m.license}</span>
                      </div>
                      <p className="text-[11px] mt-0.5 leading-snug opacity-85">{m.highlight}</p>
                    </button>
                  ))}
                </div>
              </div>
            ) : (
              <div className="p-3 rounded-xl border border-sky-500/30 bg-sky-500/8 text-xs text-slate-700 dark:text-slate-300 leading-relaxed">
                <p className="font-semibold text-slate-900 dark:text-white">Gemini Image Flash</p>
                <p className="text-[11px] mt-0.5 text-slate-600 dark:text-slate-400">
                  Cepat, tajam, mendukung prompt Bahasa Indonesia langsung menggunakan kunci Gemini bawaan atau kunci AIza pribadi Anda.
                </p>
              </div>
            )}

            <div className="space-y-1.5">
              <span className="block text-xs font-medium text-slate-700 dark:text-slate-300">
                Gaya Visual
              </span>
              <div className="flex flex-wrap gap-1.5">
                {STYLE_MODIFIERS.map((s) => (
                  <button
                    key={s.label}
                    type="button"
                    onClick={() => setStyleSuffix(s.suffix)}
                    className={`px-3 py-1.5 rounded-lg text-xs font-medium border transition-colors cursor-pointer whitespace-nowrap ${
                      styleSuffix === s.suffix
                        ? 'border-sky-500 bg-sky-500/15 text-sky-700 dark:text-sky-300'
                        : 'border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-400 hover:border-sky-500/40'
                    }`}
                  >
                    {s.label}
                  </button>
                ))}
              </div>
            </div>

            <div className="space-y-1.5">
              <span className="block text-xs font-medium text-slate-700 dark:text-slate-300">
                Rasio Gambar
              </span>
              <div className="grid grid-cols-2 gap-1.5">
                {ASPECT_OPTIONS.map((a) => (
                  <button
                    key={a.id}
                    type="button"
                    onClick={() => setAspectId(a.id)}
                    className={`px-3 py-2 rounded-lg text-xs font-medium border transition-colors cursor-pointer whitespace-nowrap tabular-nums ${
                      aspectId === a.id
                        ? 'border-sky-500 bg-sky-500/15 text-sky-700 dark:text-sky-300'
                        : 'border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-400 hover:border-sky-500/40'
                    }`}
                  >
                    {a.label}
                  </button>
                ))}
              </div>
            </div>

            {error && (
              <div className="space-y-2 p-3 rounded-xl border border-rose-500/30 bg-rose-50 dark:bg-rose-950/30 text-rose-700 dark:text-rose-300 text-xs leading-relaxed">
                <div className="flex items-start gap-2">
                  <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{error}</span>
                </div>
                <div className="flex flex-wrap gap-2 pl-6">
                  <button
                    type="button"
                    onClick={() => onOpenApiKeys(engine === 'huggingface' ? 'Hugging Face' : 'Gemini')}
                    className="px-2.5 py-1 rounded-lg bg-rose-600 hover:bg-rose-500 text-white font-medium cursor-pointer"
                  >
                    Atur Kunci API
                  </button>
                  {engine === 'huggingface' && (
                    <button
                      type="button"
                      onClick={() => {
                        setEngine('gemini');
                        handleGenerate('gemini');
                      }}
                      className="px-2.5 py-1 rounded-lg border border-rose-400/50 hover:bg-rose-500/10 font-medium cursor-pointer"
                    >
                      Pakai Gemini Image
                    </button>
                  )}
                </div>
              </div>
            )}

            <button
              type="button"
              onClick={() => handleGenerate()}
              disabled={!prompt.trim() || isGenerating}
              className="w-full inline-flex items-center justify-center gap-2 px-5 py-2.5 rounded-xl bg-sky-600 hover:bg-sky-500 disabled:bg-slate-200 dark:disabled:bg-slate-800 disabled:text-slate-400 text-white text-sm font-medium transition-colors cursor-pointer disabled:cursor-not-allowed"
            >
              {isGenerating ? (
                <>
                  <Loader2 className="w-4 h-4 animate-spin" />
                  <span>Membuat gambar ({effectiveModel.split('/').pop()})...</span>
                </>
              ) : (
                <>
                  <ImageIcon className="w-4 h-4" />
                  <span>Buat Gambar</span>
                </>
              )}
            </button>
          </div>

          {/* Preview & Gallery */}
          <div className="lg:col-span-7 space-y-4">
            <div className="p-4 sm:p-5 rounded-2xl border border-slate-200 dark:border-slate-800 panel-surface min-h-[360px] flex flex-col justify-between gap-4">
              {activeImage ? (
                <>
                  <div className="rounded-xl overflow-hidden bg-slate-950 flex items-center justify-center max-h-[500px] border border-slate-800/70">
                    <img
                      src={`data:${activeImage.mimeType};base64,${activeImage.data}`}
                      alt={activeImage.prompt}
                      className="max-h-[500px] w-auto object-contain"
                    />
                  </div>
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div className="min-w-0">
                      <p className="text-xs font-medium text-slate-900 dark:text-white truncate max-w-md">
                        {activeImage.prompt}
                      </p>
                      <p className="text-[11px] text-slate-500 dark:text-slate-400 tabular-nums">
                        {activeImage.model.split('/').pop()} · {activeImage.width}×{activeImage.height}
                      </p>
                    </div>
                    <div className="flex items-center gap-2 shrink-0">
                      {onSendImageToChat && (
                        <button
                          type="button"
                          onClick={() =>
                            onSendImageToChat(
                              activeImage.data,
                              activeImage.mimeType,
                              activeImage.prompt
                            )
                          }
                          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-slate-200 dark:border-slate-700 text-xs font-medium hover:border-sky-500 hover:text-sky-600 dark:hover:text-sky-400 transition-colors cursor-pointer whitespace-nowrap"
                        >
                          <MessageSquare className="w-3.5 h-3.5" />
                          <span>Analisis di Chat</span>
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => handleDownload(activeImage)}
                        className="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded-lg bg-sky-600 hover:bg-sky-500 text-white text-xs font-medium transition-colors cursor-pointer whitespace-nowrap"
                      >
                        <Download className="w-3.5 h-3.5" />
                        <span>Unduh</span>
                      </button>
                    </div>
                  </div>
                </>
              ) : (
                <div className="flex-1 flex flex-col items-center justify-center text-center py-12 space-y-2.5">
                  <div className="w-12 h-12 rounded-2xl bg-sky-500/10 border border-sky-500/20 flex items-center justify-center">
                    <ImageIcon className="w-6 h-6 text-sky-500" />
                  </div>
                  <p className="text-sm font-medium text-slate-700 dark:text-slate-300">
                    Hasil gambar akan muncul di sini
                  </p>
                  <p className="text-xs text-slate-500 dark:text-slate-400 max-w-sm leading-relaxed">
                    Pilih inspirasi cepat atau tulis deskripsi sendiri di sebelah kiri, lalu klik Buat Gambar. Anda dapat memakai Gemini Image atau model open-source FLUX.1 &amp; SDXL.
                  </p>
                  <a
                    href="https://huggingface.co/black-forest-labs/FLUX.1-schnell"
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex items-center gap-1 text-xs text-sky-600 dark:text-sky-400 hover:underline pt-1"
                  >
                    <span>Lihat repositori FLUX.1 Schnell</span>
                    <ExternalLink className="w-3 h-3" />
                  </a>
                </div>
              )}
            </div>

            {gallery.length > 1 && (
              <div className="space-y-2">
                <div className="flex items-center justify-between">
                  <h2 className="text-xs font-medium text-slate-500 dark:text-slate-400 tabular-nums">
                    Riwayat Gambar ({gallery.length})
                  </h2>
                  <button
                    type="button"
                    onClick={() => setGallery([])}
                    className="inline-flex items-center gap-1 text-xs text-slate-500 hover:text-rose-500 transition-colors cursor-pointer"
                  >
                    <Trash2 className="w-3 h-3" />
                    <span>Bersihkan</span>
                  </button>
                </div>
                <div className="grid grid-cols-3 sm:grid-cols-4 gap-2.5">
                  {gallery.map((item) => (
                    <button
                      key={item.id}
                      type="button"
                      onClick={() =>
                        setGallery((prev) => [item, ...prev.filter((i) => i.id !== item.id)])
                      }
                      className="group relative aspect-square rounded-xl overflow-hidden border border-slate-200 dark:border-slate-800 hover:border-sky-500 transition-colors cursor-pointer bg-slate-950"
                      title={item.prompt}
                    >
                      <img
                        src={`data:${item.mimeType};base64,${item.data}`}
                        alt={item.prompt}
                        className="w-full h-full object-cover"
                      />
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
