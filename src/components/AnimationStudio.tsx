import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertCircle,
  Code2,
  Download,
  ExternalLink,
  Film,
  KeyRound,
  Loader2,
  Pause,
  Play,
  RotateCcw,
  Volume2,
} from 'lucide-react';
import { ApiKeysState, OPEN_SOURCE_VIDEO_MODELS } from '../types';
import { apiUrl } from '../lib/api';

interface AnimationStudioProps {
  apiKeys: ApiKeysState;
  onOpenApiKeys: () => void;
  onSendScriptToVoice: (script: string) => void;
}

type AnimEngine = 'canvas' | 'opensource-video';
type AspectOption = '16:9' | '1:1' | '9:16';

interface GeneratedAnimation {
  id: string;
  title: string;
  summary: string;
  narrationScript: string;
  code: string;
  duration: number;
  aspect: AspectOption;
}

interface GeneratedVideo {
  id: string;
  model: string;
  prompt: string;
  videoUrl: string;
  mimeType: string;
}

const ANIM_STYLES = [
  'Futuristik Sinematik',
  'Motion Graphics Minimal',
  'Neon Retro Synthwave',
  'Alam & Atmosfer Tenang',
  'Geometris Modern',
];

const STARTER_PROMPTS = [
  'Roket futuristik meluncur menembus awan menuju galaksi penuh bintang dengan efek api dan partikel cahaya',
  'Gelombang energi biru membentuk bola dunia jaringan digital yang berputar halus di ruang gelap',
  'Hujan meteor bercahaya melintas di atas siluet pegunungan dan danau yang memantulkan cahaya bulan',
  'Animasi logo abstrak dari tiga lingkaran orbit bercahaya yang menyatu membentuk kristal geometri',
];

function getDimensions(aspect: AspectOption): { w: number; h: number } {
  if (aspect === '1:1') return { w: 720, h: 720 };
  if (aspect === '9:16') return { w: 540, h: 960 };
  return { w: 960, h: 540 };
}

function buildSandboxHtml(code: string, duration: number, aspect: AspectOption): string {
  const { w, h } = getDimensions(aspect);
  const safeCode = code.replace(/<\/script>/gi, '<\\/script>');

  return `<!doctype html>
<html>
<head>
<meta charset="utf-8" />
<style>
  html, body {
    margin: 0;
    padding: 0;
    width: 100%;
    height: 100%;
    background: #05080f;
    overflow: hidden;
    display: flex;
    align-items: center;
    justify-content: center;
  }
  canvas {
    width: 100%;
    height: 100%;
    object-fit: contain;
    display: block;
  }
</style>
</head>
<body>
<canvas id="c" width="${w}" height="${h}"></canvas>
<script>
  const canvas = document.getElementById('c');
  const ctx = canvas.getContext('2d');
  const DURATION = ${duration};
  let playing = true;
  let elapsed = 0;
  let lastTs = performance.now();

  let drawFrame;
  try {
    drawFrame = new Function('ctx', 'w', 'h', 't', 'duration', ${JSON.stringify(safeCode)});
  } catch (err) {
    ctx.fillStyle = '#0f172a';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.fillStyle = '#f87171';
    ctx.font = '16px monospace';
    ctx.fillText('Error sintaks: ' + err.message, 24, 48);
  }

  function step(ts) {
    const dt = Math.min(0.05, (ts - lastTs) / 1000);
    lastTs = ts;
    if (playing) {
      elapsed = (elapsed + dt) % DURATION;
    }
    if (drawFrame) {
      try {
        ctx.save();
        drawFrame(ctx, canvas.width, canvas.height, elapsed, DURATION);
        ctx.restore();
      } catch (err) {
        ctx.restore();
        ctx.fillStyle = '#0f172a';
        ctx.fillRect(0, 0, canvas.width, canvas.height);
        ctx.fillStyle = '#fbbf24';
        ctx.font = '16px monospace';
        ctx.fillText('Error render: ' + err.message, 24, 48);
      }
    }
    requestAnimationFrame(step);
  }
  requestAnimationFrame(step);

  window.addEventListener('message', async (ev) => {
    const msg = ev.data || {};
    if (msg.type === 'togglePlay') {
      playing = Boolean(msg.playing);
    } else if (msg.type === 'restart') {
      elapsed = 0;
      playing = true;
    } else if (msg.type === 'recordWebM') {
      try {
        const stream = canvas.captureStream(30);
        const mime = MediaRecorder.isTypeSupported('video/webm;codecs=vp9')
          ? 'video/webm;codecs=vp9'
          : 'video/webm';
        const recorder = new MediaRecorder(stream, { mimeType: mime, videoBitsPerSecond: 4000000 });
        const chunks = [];
        recorder.ondataavailable = (e) => {
          if (e.data && e.data.size > 0) chunks.push(e.data);
        };
        recorder.onstop = async () => {
          const blob = new Blob(chunks, { type: 'video/webm' });
          const buffer = await blob.arrayBuffer();
          parent.postMessage({ type: 'webmReady', buffer }, '*');
        };
        elapsed = 0;
        playing = true;
        recorder.start();
        setTimeout(() => {
          if (recorder.state !== 'inactive') recorder.stop();
        }, DURATION * 1000 + 150);
      } catch (err) {
        parent.postMessage({ type: 'webmError', error: err.message || 'Perekaman WebM gagal' }, '*');
      }
    }
  });
</script>
</body>
</html>`;
}

export default function AnimationStudio({
  apiKeys,
  onOpenApiKeys,
  onSendScriptToVoice,
}: AnimationStudioProps) {
  const [engine, setEngine] = useState<AnimEngine>('canvas');
  const [prompt, setPrompt] = useState(STARTER_PROMPTS[0]);
  const [style, setStyle] = useState(ANIM_STYLES[0]);
  const [duration, setDuration] = useState(6);
  const [aspect, setAspect] = useState<AspectOption>('16:9');
  const [selectedVideoModel, setSelectedVideoModel] = useState(OPEN_SOURCE_VIDEO_MODELS[0].id);

  const [isLoading, setIsLoading] = useState(false);
  const [isExportingWebM, setIsExportingWebM] = useState(false);
  const [isPlaying, setIsPlaying] = useState(true);
  const [showCode, setShowCode] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const [currentAnim, setCurrentAnim] = useState<GeneratedAnimation | null>(null);
  const [currentVideo, setCurrentVideo] = useState<GeneratedVideo | null>(null);

  const iframeRef = useRef<HTMLIFrameElement>(null);

  const sandboxHtml = useMemo(() => {
    if (!currentAnim) return '';
    return buildSandboxHtml(currentAnim.code, currentAnim.duration, currentAnim.aspect);
  }, [currentAnim]);

  useEffect(() => {
    const onMessage = (ev: MessageEvent) => {
      const msg = ev.data;
      if (!msg || typeof msg !== 'object') return;
      if (msg.type === 'webmReady' && msg.buffer) {
        const blob = new Blob([msg.buffer], { type: 'video/webm' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `${(currentAnim?.title || 'animasi_kumpulan_ai').replace(/[^a-z0-9]/gi, '_').toLowerCase()}.webm`;
        document.body.appendChild(a);
        a.click();
        a.remove();
        setTimeout(() => URL.revokeObjectURL(url), 5000);
        setIsExportingWebM(false);
      } else if (msg.type === 'webmError') {
        setErrorMsg(msg.error || 'Browser gagal mengekspor video WebM.');
        setIsExportingWebM(false);
      }
    };
    window.addEventListener('message', onMessage);
    return () => window.removeEventListener('message', onMessage);
  }, [currentAnim]);

  useEffect(() => {
    return () => {
      if (currentVideo?.videoUrl) URL.revokeObjectURL(currentVideo.videoUrl);
    };
  }, [currentVideo]);

  const handleGenerate = async () => {
    if (!prompt.trim()) {
      setErrorMsg('Deskripsikan animasi atau video yang ingin dibuat terlebih dahulu.');
      return;
    }

    setErrorMsg(null);
    setIsLoading(true);

    try {
      const headers: Record<string, string> = { 'Content-Type': 'application/json' };
      if (apiKeys.gemini.trim()) headers['x-gemini-key'] = apiKeys.gemini.trim();
      if (apiKeys.huggingface.trim()) headers['x-hf-token'] = apiKeys.huggingface.trim();

      if (engine === 'canvas') {
        const res = await fetch(apiUrl('/api/generate-animation'), {
          method: 'POST',
          headers,
          body: JSON.stringify({ prompt: prompt.trim(), style, duration }),
        });
        const data = await res.json().catch(() => ({ error: 'Gagal membaca respons server.' }));
        if (!res.ok) throw new Error(data.error || `Error HTTP ${res.status}`);

        setCurrentAnim({
          id: `anim_${Date.now()}`,
          title: data.title || 'Animasi AI',
          summary: data.summary || '',
          narrationScript: data.narrationScript || '',
          code: data.code,
          duration,
          aspect,
        });
        setIsPlaying(true);
      } else {
        const res = await fetch(apiUrl('/api/generate-video'), {
          method: 'POST',
          headers,
          body: JSON.stringify({ model: selectedVideoModel, prompt: prompt.trim() }),
        });
        const data = await res.json().catch(() => ({ error: 'Gagal membaca respons server.' }));
        if (!res.ok) throw new Error(data.error || `Error HTTP ${res.status}`);

        const binary = atob(data.videoBase64);
        const bytes = new Uint8Array(binary.length);
        for (let i = 0; i < binary.length; i++) {
          bytes[i] = binary.charCodeAt(i);
        }
        const mimeType = data.mimeType || 'video/mp4';
        const blob = new Blob([bytes], { type: mimeType });
        const videoUrl = URL.createObjectURL(blob);

        if (currentVideo?.videoUrl) URL.revokeObjectURL(currentVideo.videoUrl);
        setCurrentVideo({
          id: `vid_${Date.now()}`,
          model: data.model || selectedVideoModel,
          prompt: prompt.trim(),
          videoUrl,
          mimeType,
        });
      }
    } catch (err: any) {
      setErrorMsg(err?.message || 'Gagal menghasilkan animasi.');
    } finally {
      setIsLoading(false);
    }
  };

  const handleTogglePlay = () => {
    const next = !isPlaying;
    setIsPlaying(next);
    iframeRef.current?.contentWindow?.postMessage({ type: 'togglePlay', playing: next }, '*');
  };

  const handleRestart = () => {
    setIsPlaying(true);
    iframeRef.current?.contentWindow?.postMessage({ type: 'restart' }, '*');
  };

  const handleExportWebM = () => {
    if (!currentAnim || isExportingWebM) return;
    setErrorMsg(null);
    setIsExportingWebM(true);
    iframeRef.current?.contentWindow?.postMessage({ type: 'recordWebM' }, '*');
  };

  const handleDownloadHtml = () => {
    if (!sandboxHtml || !currentAnim) return;
    const blob = new Blob([sandboxHtml], { type: 'text/html' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `${currentAnim.title.replace(/[^a-z0-9]/gi, '_').toLowerCase() || 'animasi_ai'}.html`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  };

  const handleDownloadMp4 = () => {
    if (!currentVideo) return;
    const a = document.createElement('a');
    a.href = currentVideo.videoUrl;
    a.download = `kumpulan_ai_${currentVideo.id}.mp4`;
    document.body.appendChild(a);
    a.click();
    a.remove();
  };

  const previewAspectClass =
    aspect === '1:1'
      ? 'aspect-square max-w-[440px] mx-auto'
      : aspect === '9:16'
      ? 'aspect-[9/16] max-w-[300px] mx-auto'
      : 'aspect-video w-full';

  return (
    <div className="flex-1 overflow-y-auto px-4 sm:px-6 py-6">
      <div className="max-w-5xl mx-auto space-y-8">
        {/* Heading */}
        <div className="space-y-1.5">
          <h1 className="text-2xl sm:text-3xl font-semibold font-display tracking-tight text-slate-950 dark:text-white">
            Studio Animasi & Video AI
          </h1>
          <p className="text-sm text-slate-600 dark:text-slate-400">
            Buat animasi 60fps instan langsung dari teks (ekspor WebM & HTML), atau jalankan model video open-source seperti Wan 2.2, LTX-Video, CogVideoX, dan HunyuanVideo.
          </p>
        </div>

        {/* Workspace */}
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          {/* Left: Prompt & Settings */}
          <div className="lg:col-span-5 space-y-4 p-5 rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0d1320]">
            {/* Engine Tabs */}
            <div className="flex items-center gap-1 p-1 rounded-xl bg-slate-100 dark:bg-slate-950">
              <button
                type="button"
                onClick={() => {
                  setEngine('canvas');
                  setErrorMsg(null);
                }}
                className={`flex-1 px-3 py-1.5 rounded-lg text-xs font-medium transition-all whitespace-nowrap cursor-pointer ${
                  engine === 'canvas'
                    ? 'bg-white dark:bg-slate-800 text-slate-950 dark:text-white shadow-sm'
                    : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                }`}
              >
                Animasi Instan (Gratis)
              </button>
              <button
                type="button"
                onClick={() => {
                  setEngine('opensource-video');
                  setErrorMsg(null);
                }}
                className={`flex-1 px-3 py-1.5 rounded-lg text-xs font-medium transition-all whitespace-nowrap cursor-pointer ${
                  engine === 'opensource-video'
                    ? 'bg-white dark:bg-slate-800 text-slate-950 dark:text-white shadow-sm'
                    : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                }`}
              >
                Video Open-Source
              </button>
            </div>

            {engine === 'opensource-video' && !apiKeys.huggingface.trim() && (
              <div className="flex flex-col gap-2.5 p-3.5 rounded-xl border border-amber-500/30 bg-amber-50 dark:bg-amber-950/25 text-xs text-amber-800 dark:text-amber-300">
                <span>
                  Model video open-source berjalan melalui Hugging Face Inference Providers dan memerlukan token gratis <span className="font-mono">hf_...</span>.
                </span>
                <button
                  type="button"
                  onClick={onOpenApiKeys}
                  className="self-start inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-amber-600 hover:bg-amber-500 text-white font-medium cursor-pointer"
                >
                  <KeyRound className="w-3.5 h-3.5" />
                  <span>Tambahkan Token HF</span>
                </button>
              </div>
            )}

            <div className="space-y-1.5">
              <label
                htmlFor="anim-prompt-input"
                className="block text-xs font-medium text-slate-700 dark:text-slate-300"
              >
                Deskripsi animasi / adegan
              </label>
              <textarea
                id="anim-prompt-input"
                rows={4}
                value={prompt}
                onChange={(e) => setPrompt(e.target.value)}
                placeholder="Contoh: Roket futuristik meluncur ke luar angkasa dengan jejak cahaya biru..."
                className="w-full p-3.5 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 text-sm outline-none focus:border-sky-500 leading-relaxed resize-y"
              />
              <div className="flex flex-wrap gap-1.5 pt-0.5">
                {['Roket Galaksi', 'Bola Dunia Digital', 'Hujan Meteor', 'Logo Orbit'].map((label, i) => (
                  <button
                    key={label}
                    type="button"
                    onClick={() => setPrompt(STARTER_PROMPTS[i])}
                    className="px-2.5 py-1 rounded-md text-[11px] border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 hover:border-sky-500 hover:text-sky-600 dark:hover:text-sky-300 transition-colors cursor-pointer"
                  >
                    {label}
                  </button>
                ))}
              </div>
            </div>

            {engine === 'canvas' ? (
              <div className="grid grid-cols-2 gap-3">
                <div className="col-span-2 space-y-1">
                  <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                    Gaya Visual
                  </label>
                  <select
                    value={style}
                    onChange={(e) => setStyle(e.target.value)}
                    className="w-full px-3 py-2 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 text-xs sm:text-sm outline-none focus:border-sky-500"
                  >
                    {ANIM_STYLES.map((s) => (
                      <option key={s} value={s}>
                        {s}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="space-y-1">
                  <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                    Rasio
                  </label>
                  <select
                    value={aspect}
                    onChange={(e) => setAspect(e.target.value as AspectOption)}
                    className="w-full px-3 py-2 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 text-xs sm:text-sm outline-none focus:border-sky-500"
                  >
                    <option value="16:9">16:9 (Landscape)</option>
                    <option value="1:1">1:1 (Persegi)</option>
                    <option value="9:16">9:16 (Vertikal)</option>
                  </select>
                </div>

                <div className="space-y-1">
                  <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                    Durasi Loop
                  </label>
                  <select
                    value={duration}
                    onChange={(e) => setDuration(Number(e.target.value))}
                    className="w-full px-3 py-2 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 text-xs sm:text-sm outline-none focus:border-sky-500"
                  >
                    <option value={4}>4 detik</option>
                    <option value={6}>6 detik</option>
                    <option value={10}>10 detik</option>
                  </select>
                </div>
              </div>
            ) : (
              <div className="space-y-1">
                <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                  Pilih Model Video Open-Source
                </label>
                <select
                  value={selectedVideoModel}
                  onChange={(e) => setSelectedVideoModel(e.target.value)}
                  className="w-full px-3 py-2.5 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 text-xs sm:text-sm outline-none focus:border-sky-500"
                >
                  {OPEN_SOURCE_VIDEO_MODELS.map((m) => (
                    <option key={m.id} value={m.id}>
                      {m.name} — {m.developer} ({m.license})
                    </option>
                  ))}
                </select>
              </div>
            )}

            {errorMsg && (
              <div className="flex items-start gap-2 p-3 rounded-xl border border-rose-500/30 bg-rose-50 dark:bg-rose-950/30 text-xs text-rose-700 dark:text-rose-300">
                <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                <span>{errorMsg}</span>
              </div>
            )}

            <button
              type="button"
              onClick={handleGenerate}
              disabled={isLoading}
              className="w-full flex items-center justify-center gap-2 py-3 px-4 rounded-xl bg-sky-600 hover:bg-sky-500 disabled:opacity-60 text-white text-sm font-medium transition-colors cursor-pointer"
            >
              {isLoading ? (
                <>
                  <Loader2 className="w-4 h-4 animate-spin" />
                  <span>{engine === 'canvas' ? 'Membuat Animasi...' : 'Merender Video...'}</span>
                </>
              ) : (
                <>
                  <Film className="w-4 h-4" />
                  <span>{engine === 'canvas' ? 'Buat Animasi Instan' : 'Generate Video AI'}</span>
                </>
              )}
            </button>
          </div>

          {/* Right: Live Preview Stage */}
          <div className="lg:col-span-7 space-y-4">
            <div className="p-4 sm:p-5 rounded-2xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0d1320] space-y-4">
              {engine === 'canvas' ? (
                currentAnim ? (
                  <>
                    <div className="flex flex-wrap items-baseline justify-between gap-2">
                      <div>
                        <h2 className="text-base font-semibold font-display text-slate-950 dark:text-white">
                          {currentAnim.title}
                        </h2>
                        <p className="text-xs text-slate-500 dark:text-slate-400">
                          {currentAnim.summary}
                        </p>
                      </div>
                      <span className="text-xs text-slate-500 dark:text-slate-400 tabular-nums">
                        {currentAnim.aspect} · {currentAnim.duration} dtk
                      </span>
                    </div>

                    <div className={`rounded-xl overflow-hidden border border-slate-200 dark:border-slate-800 bg-[#05080f] ${previewAspectClass}`}>
                      <iframe
                        ref={iframeRef}
                        title={currentAnim.title}
                        sandbox="allow-scripts"
                        srcDoc={sandboxHtml}
                        className="w-full h-full border-0"
                      />
                    </div>

                    {/* Controls */}
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={handleTogglePlay}
                          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                        >
                          {isPlaying ? <Pause className="w-3.5 h-3.5" /> : <Play className="w-3.5 h-3.5" />}
                          <span>{isPlaying ? 'Jeda' : 'Putar'}</span>
                        </button>
                        <button
                          type="button"
                          onClick={handleRestart}
                          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                        >
                          <RotateCcw className="w-3.5 h-3.5" />
                          <span>Ulang</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => setShowCode((p) => !p)}
                          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium border border-slate-200 dark:border-slate-700 hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer"
                        >
                          <Code2 className="w-3.5 h-3.5" />
                          <span>Kode</span>
                        </button>
                      </div>

                      <div className="flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={handleDownloadHtml}
                          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium border border-slate-200 dark:border-slate-700 hover:border-sky-500 text-slate-700 dark:text-slate-200 cursor-pointer"
                        >
                          <Download className="w-3.5 h-3.5" />
                          <span>.HTML</span>
                        </button>
                        <button
                          type="button"
                          onClick={handleExportWebM}
                          disabled={isExportingWebM}
                          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium bg-sky-600 hover:bg-sky-500 disabled:opacity-60 text-white cursor-pointer"
                        >
                          {isExportingWebM ? (
                            <Loader2 className="w-3.5 h-3.5 animate-spin" />
                          ) : (
                            <Download className="w-3.5 h-3.5" />
                          )}
                          <span>{isExportingWebM ? 'Merekam...' : 'Ekspor .WEBM'}</span>
                        </button>
                      </div>
                    </div>

                    {currentAnim.narrationScript && (
                      <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-slate-950/70 border border-slate-200/80 dark:border-slate-800 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                        <div className="min-w-0 space-y-0.5">
                          <span className="text-[11px] font-medium text-slate-500 dark:text-slate-400">
                            Naskah voiceover otomatis
                          </span>
                          <p className="text-xs text-slate-800 dark:text-slate-200 leading-relaxed">
                            {currentAnim.narrationScript}
                          </p>
                        </div>
                        <button
                          type="button"
                          onClick={() => onSendScriptToVoice(currentAnim.narrationScript)}
                          className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium bg-slate-900 dark:bg-slate-800 text-white hover:bg-sky-600 transition-colors whitespace-nowrap shrink-0 cursor-pointer"
                        >
                          <Volume2 className="w-3.5 h-3.5" />
                          <span>Buat Suaranya</span>
                        </button>
                      </div>
                    )}

                    {showCode && (
                      <pre className="p-3.5 rounded-xl bg-slate-950 text-slate-100 border border-slate-800 text-xs font-mono overflow-x-auto max-h-64 leading-relaxed">
                        <code>{currentAnim.code}</code>
                      </pre>
                    )}
                  </>
                ) : (
                  <div className="aspect-video rounded-xl border border-dashed border-slate-300 dark:border-slate-700 flex flex-col items-center justify-center text-center p-6 space-y-2">
                    <Film className="w-8 h-8 text-sky-500/70" />
                    <p className="text-sm font-medium text-slate-700 dark:text-slate-300">
                      Pratinjau animasi akan muncul di sini
                    </p>
                    <p className="text-xs text-slate-500 dark:text-slate-400 max-w-sm">
                      Tulis deskripsi di sebelah kiri dan klik Buat Animasi Instan. Hasilnya dapat langsung direkam menjadi file video .WEBM atau diunduh sebagai .HTML.
                    </p>
                  </div>
                )
              ) : currentVideo ? (
                <div className="space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="min-w-0">
                      <h2 className="text-sm font-semibold font-display truncate">
                        {currentVideo.model}
                      </h2>
                      <p className="text-xs text-slate-500 dark:text-slate-400 truncate">
                        {currentVideo.prompt}
                      </p>
                    </div>
                    <button
                      type="button"
                      onClick={handleDownloadMp4}
                      className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium bg-sky-600 hover:bg-sky-500 text-white shrink-0 cursor-pointer"
                    >
                      <Download className="w-3.5 h-3.5" />
                      <span>Unduh .MP4</span>
                    </button>
                  </div>
                  <video
                    src={currentVideo.videoUrl}
                    controls
                    autoPlay
                    loop
                    className="w-full rounded-xl border border-slate-200 dark:border-slate-800 bg-black"
                  />
                </div>
              ) : (
                <div className="aspect-video rounded-xl border border-dashed border-slate-300 dark:border-slate-700 flex flex-col items-center justify-center text-center p-6 space-y-2">
                  <Film className="w-8 h-8 text-sky-500/70" />
                  <p className="text-sm font-medium text-slate-700 dark:text-slate-300">
                    Hasil video open-source akan tampil di sini
                  </p>
                  <p className="text-xs text-slate-500 dark:text-slate-400 max-w-sm">
                    Pilih model (Wan 2.2, LTX-Video, CogVideoX, atau HunyuanVideo), pastikan token Hugging Face sudah tersimpan, lalu tekan Generate Video AI.
                  </p>
                </div>
              )}
            </div>
          </div>
        </div>

        {/* Open-Source Video Catalog */}
        <section className="space-y-3 pt-2">
          <div className="flex flex-wrap items-baseline justify-between gap-2">
            <h2 className="text-base font-semibold font-display text-slate-950 dark:text-white">
              Rekomendasi Model Video & Animasi Open-Source Terbaik
            </h2>
            <span className="text-xs text-slate-500 dark:text-slate-400">
              Terverifikasi di Hugging Face · Siap dipakai lokal atau via API
            </span>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
            {OPEN_SOURCE_VIDEO_MODELS.map((m) => (
              <a
                key={m.id}
                href={m.repoUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="group p-4 rounded-xl border border-slate-200 dark:border-slate-800 bg-white dark:bg-[#0d1320] hover:border-sky-500/60 transition-colors flex flex-col justify-between gap-2"
              >
                <div className="space-y-1">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-sm font-semibold font-display text-slate-900 dark:text-white group-hover:text-sky-600 dark:group-hover:text-sky-400 transition-colors">
                      {m.name}
                    </span>
                    <ExternalLink className="w-3.5 h-3.5 text-slate-400 shrink-0" />
                  </div>
                  <p className="text-[11px] text-slate-500 dark:text-slate-400">
                    {m.developer} · {m.license}
                  </p>
                  <p className="text-xs text-slate-600 dark:text-slate-400 leading-relaxed pt-1">
                    {m.highlight}
                  </p>
                </div>
                {m.vramNote && (
                  <span className="text-[11px] font-mono text-slate-400 pt-1">
                    {m.vramNote}
                  </span>
                )}
              </a>
            ))}
          </div>
        </section>
      </div>
    </div>
  );
}
