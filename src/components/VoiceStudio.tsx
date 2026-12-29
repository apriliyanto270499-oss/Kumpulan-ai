import React, { useEffect, useRef, useState } from 'react';
import {
  AlertCircle,
  Download,
  ExternalLink,
  KeyRound,
  Loader2,
  Pause,
  Play,
  Plus,
  Square,
  Trash2,
  Volume2,
} from 'lucide-react';
import { ApiKeysState, OPEN_SOURCE_TTS_MODELS } from '../types';
import { apiUrl } from '../lib/api';

interface VoiceStudioProps {
  apiKeys: ApiKeysState;
  onOpenApiKeys: (searchQuery?: string) => void;
  initialText?: string;
}

type VoiceEngine = 'gemini-lite' | 'gemini-dialogue' | 'kokoro' | 'browser';

interface DialogueLine {
  id: string;
  speaker: string;
  voice: string;
  style: string;
  text: string;
}

interface GeneratedClip {
  id: string;
  title: string;
  engineLabel: string;
  audioUrl: string;
  mimeType: string;
  createdAt: number;
}

const GEMINI_VOICES = [
  { id: 'Kore', label: 'Kore (Tegas & Jernih)' },
  { id: 'Puck', label: 'Puck (Ceria & Aktif)' },
  { id: 'Zephyr', label: 'Zephyr (Hangat & Halus)' },
  { id: 'Charon', label: 'Charon (Berat & Tenang)' },
  { id: 'Fenrir', label: 'Fenrir (Bersemangat)' },
];

const KOKORO_VOICES = [
  { id: 'af_heart', label: 'Heart · Wanita Hangat (US)' },
  { id: 'af_bella', label: 'Bella · Wanita Jernih (US)' },
  { id: 'am_adam', label: 'Adam · Pria Tegas (US)' },
  { id: 'bf_emma', label: 'Emma · Wanita Elegan (UK)' },
  { id: 'bm_george', label: 'George · Pria Narator (UK)' },
];

const LANGUAGES = [
  { code: 'id-ID', label: 'Bahasa Indonesia' },
  { code: 'en-US', label: 'English (US)' },
  { code: 'ja-JP', label: 'Japanese' },
  { code: 'ar-SA', label: 'Arabic' },
  { code: 'ms-MY', label: 'Bahasa Melayu' },
];

const STYLE_PRESETS = [
  'Natural, jelas, dan bersahabat',
  'Pembawa berita profesional dan tegas',
  'Narator dokumenter yang tenang dan dalam',
  'Ceria, antusias, dan cocok untuk konten media sosial',
  'Lembut dan menenangkan untuk cerita sebelum tidur',
];

const SCRIPT_PRESETS = [
  {
    label: 'Intro Kumpulan AI',
    text: 'Selamat datang di Kumpulan AI. Sekarang Anda dapat mengubah teks menjadi suara alami atau membuat gambar dan animasi langsung dari satu tempat.',
  },
  {
    label: 'Berita Singkat',
    text: 'Perkembangan model AI open-source kini memungkinkan siapa saja menjalankan kecerdasan buatan yang cepat, hemat, dan aman untuk kreativitas sehari-hari.',
  },
  {
    label: 'Kokoro English',
    text: 'Welcome to Kumpulan AI Studio. Kokoro generates crisp, expressive neural speech with lightweight open-source weights.',
  },
];

export default function VoiceStudio({ apiKeys, onOpenApiKeys, initialText }: VoiceStudioProps) {
  const [engine, setEngine] = useState<VoiceEngine>('gemini-lite');
  const [text, setText] = useState(
    initialText || SCRIPT_PRESETS[0].text
  );
  const [voice, setVoice] = useState('Kore');
  const [kokoroVoice, setKokoroVoice] = useState('af_heart');
  const [language, setLanguage] = useState('id-ID');
  const [style, setStyle] = useState(STYLE_PRESETS[0]);

  const [dialogueLines, setDialogueLines] = useState<DialogueLine[]>([
    {
      id: 'd1',
      speaker: 'Raka',
      voice: 'Puck',
      style: 'Host podcast yang antusias dan ramah',
      text: 'Halo semua! Hari ini kita bahas AI suara dan gambar yang gratis dan open source.',
    },
    {
      id: 'd2',
      speaker: 'Sinta',
      voice: 'Kore',
      style: 'Rekan bicara yang cerdas dan santai',
      text: 'Betul banget, sekarang siapa saja bisa bikin konten kreatif langsung tanpa ribet.',
    },
  ]);

  // Browser Web Speech state
  const [browserVoices, setBrowserVoices] = useState<SpeechSynthesisVoice[]>([]);
  const [selectedBrowserVoice, setSelectedBrowserVoice] = useState('');
  const [rate, setRate] = useState(1.0);
  const [pitch, setPitch] = useState(1.0);
  const [isSpeakingBrowser, setIsSpeakingBrowser] = useState(false);

  const [isLoading, setIsLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [clips, setClips] = useState<GeneratedClip[]>([]);
  const [activeClipId, setActiveClipId] = useState<string | null>(null);
  const [isPlaying, setIsPlaying] = useState(false);

  const audioRef = useRef<HTMLAudioElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const audioCtxRef = useRef<AudioContext | null>(null);
  const analyserRef = useRef<AnalyserNode | null>(null);
  const sourceRef = useRef<MediaElementAudioSourceNode | null>(null);
  const rafRef = useRef<number | null>(null);

  useEffect(() => {
    if (initialText && initialText.trim()) {
      setText(initialText);
    }
  }, [initialText]);

  useEffect(() => {
    if (typeof window === 'undefined' || !('speechSynthesis' in window)) return;
    const loadVoices = () => {
      const rawList = window.speechSynthesis.getVoices();
      const seen = new Set<string>();
      const uniqueList: SpeechSynthesisVoice[] = [];
      for (const v of rawList) {
        const sig = `${v.voiceURI || v.name}__${v.lang}`;
        if (!seen.has(sig)) {
          seen.add(sig);
          uniqueList.push(v);
        }
      }
      setBrowserVoices(uniqueList);
      if (uniqueList.length > 0 && !selectedBrowserVoice) {
        const idIdx = uniqueList.findIndex((v) => v.lang.toLowerCase().startsWith('id'));
        const chosenIdx = idIdx >= 0 ? idIdx : 0;
        const chosen = uniqueList[chosenIdx];
        setSelectedBrowserVoice(`${chosen.voiceURI || chosen.name}__${chosen.lang}__${chosenIdx}`);
      }
    };
    loadVoices();
    window.speechSynthesis.onvoiceschanged = loadVoices;
    return () => {
      window.speechSynthesis.cancel();
    };
  }, []);

  useEffect(() => {
    return () => {
      if (rafRef.current) cancelAnimationFrame(rafRef.current);
      clips.forEach((c) => URL.revokeObjectURL(c.audioUrl));
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const drawWaveform = () => {
    const canvas = canvasRef.current;
    const analyser = analyserRef.current;
    if (!canvas || !analyser) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const bufferLength = analyser.frequencyBinCount;
    const dataArray = new Uint8Array(bufferLength);

    const render = () => {
      rafRef.current = requestAnimationFrame(render);
      analyser.getByteFrequencyData(dataArray);

      const w = canvas.width;
      const h = canvas.height;
      ctx.clearRect(0, 0, w, h);

      const barCount = 48;
      const step = Math.max(1, Math.floor(bufferLength / barCount));
      const gap = 3;
      const barWidth = (w - gap * (barCount - 1)) / barCount;

      for (let i = 0; i < barCount; i++) {
        const value = dataArray[i * step] || 0;
        const barH = Math.max(4, (value / 255) * (h - 8));
        const x = i * (barWidth + gap);
        const y = (h - barH) / 2;

        ctx.fillStyle = value > 120 ? '#38bdf8' : '#0284c7';
        ctx.beginPath();
        ctx.roundRect(x, y, barWidth, barH, 3);
        ctx.fill();
      }
    };
    render();
  };

  const ensureAudioAnalyser = () => {
    const el = audioRef.current;
    if (!el || sourceRef.current) return;
    try {
      const AudioCtx = window.AudioContext || (window as any).webkitAudioContext;
      const ctx = new AudioCtx();
      const analyser = ctx.createAnalyser();
      analyser.fftSize = 128;
      const source = ctx.createMediaElementSource(el);
      source.connect(analyser);
      analyser.connect(ctx.destination);
      audioCtxRef.current = ctx;
      analyserRef.current = analyser;
      sourceRef.current = source;
    } catch {
      // Fallback safely if AudioContext fails
    }
  };

  const activeClip = clips.find((c) => c.id === activeClipId) || clips[0] || null;

  const playClip = async (clip: GeneratedClip) => {
    setActiveClipId(clip.id);
    const el = audioRef.current;
    if (!el) return;
    if (el.src !== clip.audioUrl) {
      el.src = clip.audioUrl;
    }
    ensureAudioAnalyser();
    if (audioCtxRef.current?.state === 'suspended') {
      await audioCtxRef.current.resume().catch(() => {});
    }
    el.play().catch(() => {});
    setIsPlaying(true);
    drawWaveform();
  };

  const handleTogglePlay = () => {
    const el = audioRef.current;
    if (!el || !activeClip) return;
    if (isPlaying) {
      el.pause();
      setIsPlaying(false);
    } else {
      playClip(activeClip);
    }
  };

  const handleBrowserSpeak = () => {
    if (!('speechSynthesis' in window)) {
      setErrorMsg('Browser ini tidak mendukung Web Speech API.');
      return;
    }
    if (isSpeakingBrowser) {
      window.speechSynthesis.cancel();
      setIsSpeakingBrowser(false);
      return;
    }
    if (!text.trim()) {
      setErrorMsg('Masukkan teks terlebih dahulu.');
      return;
    }
    setErrorMsg(null);
    window.speechSynthesis.cancel();
    const utter = new SpeechSynthesisUtterance(text.trim());
    const found = browserVoices.find(
      (v, idx) => `${v.voiceURI || v.name}__${v.lang}__${idx}` === selectedBrowserVoice
    );
    if (found) utter.voice = found;
    utter.rate = rate;
    utter.pitch = pitch;
    utter.onstart = () => setIsSpeakingBrowser(true);
    utter.onend = () => setIsSpeakingBrowser(false);
    utter.onerror = () => setIsSpeakingBrowser(false);
    window.speechSynthesis.speak(utter);
  };

  const handleGenerate = async (overrideEngine?: VoiceEngine) => {
    const chosenEngine = overrideEngine || engine;
    if (chosenEngine === 'browser') {
      handleBrowserSpeak();
      return;
    }

    setErrorMsg(null);
    setIsLoading(true);

    try {
      const headers: Record<string, string> = { 'Content-Type': 'application/json' };
      if (apiKeys.gemini.trim()) headers['x-gemini-key'] = apiKeys.gemini.trim();
      if (apiKeys.huggingface.trim()) headers['x-hf-token'] = apiKeys.huggingface.trim();

      const body =
        chosenEngine === 'gemini-dialogue'
          ? {
              engine: 'gemini-dialogue',
              dialogueLines: dialogueLines.map((l) => ({
                speaker: l.speaker,
                voice: l.voice,
                style: l.style,
                text: l.text,
              })),
            }
          : {
              engine: chosenEngine,
              text,
              voice: chosenEngine === 'kokoro' ? kokoroVoice : voice,
              language,
              style,
            };

      const res = await fetch(apiUrl('/api/tts'), {
        method: 'POST',
        headers,
        body: JSON.stringify(body),
      });

      const data = await res.json().catch(() => ({ error: 'Gagal membaca respons server.' }));
      if (!res.ok || !data?.audioBase64) {
        throw new Error(data?.error || `Error HTTP ${res.status}`);
      }

      const binary = atob(data.audioBase64);
      const bytes = new Uint8Array(binary.length);
      for (let i = 0; i < binary.length; i++) {
        bytes[i] = binary.charCodeAt(i);
      }
      const mimeType = data.mimeType || 'audio/wav';
      const blob = new Blob([bytes], { type: mimeType });
      const audioUrl = URL.createObjectURL(blob);

      const engineLabel =
        chosenEngine === 'kokoro'
          ? `Kokoro-82M · ${kokoroVoice}`
          : chosenEngine === 'gemini-dialogue'
          ? 'Gemini Dialog 2 Suara'
          : `Gemini TTS · ${voice}`;

      const snippet =
        chosenEngine === 'gemini-dialogue'
          ? `${dialogueLines[0]?.speaker || 'Dialog'} & ${dialogueLines[1]?.speaker || 'Rekan'}`
          : text.trim().slice(0, 36);

      const clip: GeneratedClip = {
        id: `clip_${Date.now()}`,
        title: snippet || 'Audio AI',
        engineLabel,
        audioUrl,
        mimeType,
        createdAt: Date.now(),
      };

      setClips((prev) => [clip, ...prev]);
      setActiveClipId(clip.id);
      setTimeout(() => playClip(clip), 60);
    } catch (err: any) {
      setErrorMsg(err?.message || 'Gagal menghasilkan suara.');
    } finally {
      setIsLoading(false);
    }
  };

  const handleDownloadClip = (clip: GeneratedClip) => {
    const ext = clip.mimeType.includes('flac')
      ? 'flac'
      : clip.mimeType.includes('mpeg') || clip.mimeType.includes('mp3')
      ? 'mp3'
      : 'wav';
    const a = document.createElement('a');
    a.href = clip.audioUrl;
    a.download = `${clip.title.replace(/[^a-z0-9]/gi, '_').toLowerCase() || 'suara_ai'}.${ext}`;
    document.body.appendChild(a);
    a.click();
    a.remove();
  };

  const engineTabs: { id: VoiceEngine; label: string }[] = [
    { id: 'gemini-lite', label: 'Gemini TTS' },
    { id: 'gemini-dialogue', label: 'Dialog 2 Suara' },
    { id: 'kokoro', label: 'Kokoro-82M (HF)' },
    { id: 'browser', label: 'Browser Offline' },
  ];

  return (
    <div className="flex-1 overflow-y-auto px-4 sm:px-6 py-6">
      <div className="max-w-5xl mx-auto space-y-8 animate-rise">
        {/* Heading */}
        <div className="space-y-1.5">
          <h1 className="text-2xl sm:text-3xl font-semibold font-display tracking-tight text-slate-950 dark:text-white">
            Studio Suara AI
          </h1>
          <p className="text-sm text-slate-600 dark:text-slate-400">
            Ubah teks menjadi suara alami atau dialog podcast menggunakan Gemini TTS bawaan, Kokoro-82M open-source (HF Inference Providers), atau sintesis browser offline.
          </p>
        </div>

        {/* Main Workspace Split */}
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          {/* Left: Generator Controls */}
          <div className="lg:col-span-7 space-y-5 p-5 rounded-2xl border border-slate-200 dark:border-slate-800 panel-surface">
            {/* Engine Switcher */}
            <div className="flex items-center gap-1 p-1 rounded-xl bg-slate-100 dark:bg-slate-950 overflow-x-auto">
              {engineTabs.map((tab) => {
                const active = engine === tab.id;
                return (
                  <button
                    key={tab.id}
                    type="button"
                    onClick={() => {
                      setEngine(tab.id);
                      setErrorMsg(null);
                    }}
                    className={`px-3 py-1.5 rounded-lg text-xs font-medium transition-all whitespace-nowrap shrink-0 cursor-pointer ${
                      active
                        ? 'bg-white dark:bg-slate-800 text-slate-950 dark:text-white shadow-sm'
                        : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200'
                    }`}
                  >
                    {tab.label}
                  </button>
                );
              })}
            </div>

            {engine === 'kokoro' && !apiKeys.huggingface.trim() && (
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 p-3.5 rounded-xl border border-amber-500/30 bg-amber-50 dark:bg-amber-950/25 text-xs text-amber-800 dark:text-amber-300">
                <span>
                  Kokoro-82M (Apache-2.0) memakai token Hugging Face (hf_...) dengan izin Inference Providers.
                </span>
                <button
                  type="button"
                  onClick={() => onOpenApiKeys('Hugging Face')}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-amber-600 hover:bg-amber-500 text-white font-medium whitespace-nowrap shrink-0 cursor-pointer"
                >
                  <KeyRound className="w-3.5 h-3.5" />
                  <span>Isi Token HF</span>
                </button>
              </div>
            )}

            {/* Text Input for Single Speaker / Kokoro / Browser */}
            {engine !== 'gemini-dialogue' ? (
              <div className="space-y-4">
                <div className="space-y-1.5">
                  <div className="flex items-center justify-between">
                    <label
                      htmlFor="voice-text-input"
                      className="text-xs font-medium text-slate-700 dark:text-slate-300"
                    >
                      Naskah teks
                    </label>
                    <span className="text-[11px] text-slate-400 tabular-nums">
                      {text.length} karakter
                    </span>
                  </div>
                  <textarea
                    id="voice-text-input"
                    rows={5}
                    value={text}
                    onChange={(e) => setText(e.target.value)}
                    placeholder="Tulis teks yang ingin dibacakan oleh AI..."
                    className="w-full p-3.5 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 text-sm outline-none focus:border-sky-500 leading-relaxed resize-y"
                  />
                  <div className="flex flex-wrap gap-1.5 pt-0.5">
                    {SCRIPT_PRESETS.map((preset) => (
                      <button
                        key={preset.label}
                        type="button"
                        onClick={() => setText(preset.text)}
                        className="px-2.5 py-1 rounded-lg text-[11px] border border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-300 hover:border-sky-500/60 hover:text-sky-600 dark:hover:text-sky-400 transition-colors cursor-pointer"
                      >
                        + {preset.label}
                      </button>
                    ))}
                  </div>
                </div>

                {engine === 'gemini-lite' && (
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                    <div className="space-y-1">
                      <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                        Karakter Suara
                      </label>
                      <select
                        value={voice}
                        onChange={(e) => setVoice(e.target.value)}
                        className="w-full px-3 py-2.5 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 text-xs sm:text-sm outline-none focus:border-sky-500"
                      >
                        {GEMINI_VOICES.map((v) => (
                          <option key={v.id} value={v.id}>
                            {v.label}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div className="space-y-1">
                      <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                        Bahasa
                      </label>
                      <select
                        value={language}
                        onChange={(e) => setLanguage(e.target.value)}
                        className="w-full px-3 py-2.5 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 text-xs sm:text-sm outline-none focus:border-sky-500"
                      >
                        {LANGUAGES.map((l) => (
                          <option key={l.code} value={l.code}>
                            {l.label}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div className="sm:col-span-2 space-y-1.5">
                      <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                        Gaya & Intonasi Suara
                      </label>
                      <input
                        type="text"
                        value={style}
                        onChange={(e) => setStyle(e.target.value)}
                        placeholder="Contoh: Natural, tenang, seperti penyiar radio"
                        className="w-full px-3 py-2 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 text-xs sm:text-sm outline-none focus:border-sky-500"
                      />
                      <div className="flex flex-wrap gap-1.5 pt-0.5">
                        {STYLE_PRESETS.slice(0, 3).map((preset) => (
                          <button
                            key={preset}
                            type="button"
                            onClick={() => setStyle(preset)}
                            className="px-2.5 py-1 rounded-md text-[11px] border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 hover:border-sky-500 hover:text-sky-600 dark:hover:text-sky-300 transition-colors cursor-pointer"
                          >
                            {preset.split(' ').slice(0, 3).join(' ')}
                          </button>
                        ))}
                      </div>
                    </div>
                  </div>
                )}

                {engine === 'kokoro' && (
                  <div className="space-y-3">
                    <div className="space-y-1">
                      <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                        Karakter Suara Kokoro-82M
                      </label>
                      <select
                        value={kokoroVoice}
                        onChange={(e) => setKokoroVoice(e.target.value)}
                        className="w-full px-3 py-2.5 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 text-xs sm:text-sm outline-none focus:border-sky-500"
                      >
                        {KOKORO_VOICES.map((v) => (
                          <option key={v.id} value={v.id}>
                            {v.label}
                          </option>
                        ))}
                      </select>
                    </div>
                    <p className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
                      Tips: Model <span className="font-mono text-slate-700 dark:text-slate-200">hexgrad/Kokoro-82M</span> dirutekan otomatis lewat DeepInfra / fal-ai di Hugging Face Router dan paling jernih untuk naskah Bahasa Inggris. Untuk Bahasa Indonesia alami, pakai tab Gemini TTS.
                    </p>
                  </div>
                )}

                {engine === 'browser' && (
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                    <div className="sm:col-span-2 space-y-1">
                      <label className="block text-xs font-medium text-slate-600 dark:text-slate-400">
                        Suara Perangkat
                      </label>
                      <select
                        value={selectedBrowserVoice}
                        onChange={(e) => setSelectedBrowserVoice(e.target.value)}
                        className="w-full px-3 py-2.5 rounded-xl border border-slate-200 dark:border-slate-700/80 bg-slate-50 dark:bg-slate-950/80 text-xs outline-none focus:border-sky-500"
                      >
                        {browserVoices.map((v, idx) => {
                          const uniqueKey = `${v.voiceURI || v.name}__${v.lang}__${idx}`;
                          return (
                            <option key={uniqueKey} value={uniqueKey}>
                              {v.name} ({v.lang})
                            </option>
                          );
                        })}
                      </select>
                    </div>

                    <div className="space-y-1">
                      <div className="flex justify-between text-xs text-slate-600 dark:text-slate-400">
                        <span>Kecepatan</span>
                        <span className="tabular-nums">{rate.toFixed(1)}x</span>
                      </div>
                      <input
                        type="range"
                        min="0.6"
                        max="1.8"
                        step="0.1"
                        value={rate}
                        onChange={(e) => setRate(Number(e.target.value))}
                        className="w-full accent-sky-600"
                      />
                    </div>

                    <div className="space-y-1">
                      <div className="flex justify-between text-xs text-slate-600 dark:text-slate-400">
                        <span>Nada</span>
                        <span className="tabular-nums">{pitch.toFixed(1)}</span>
                      </div>
                      <input
                        type="range"
                        min="0.6"
                        max="1.6"
                        step="0.1"
                        value={pitch}
                        onChange={(e) => setPitch(Number(e.target.value))}
                        className="w-full accent-sky-600"
                      />
                    </div>
                  </div>
                )}
              </div>
            ) : (
              /* Dual Speaker Podcast Dialogue Mode */
              <div className="space-y-3">
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  Buat dialog dua pembicara dalam satu file audio WAV. Anda juga bisa menambahkan ekspresi seperti <span className="font-mono">&lt;laugh&gt;</span> atau <span className="font-mono">&lt;breath&gt;</span>.
                </p>
                {dialogueLines.map((line, idx) => (
                  <div
                    key={line.id}
                    className="p-3 rounded-xl border border-slate-200 dark:border-slate-800 bg-slate-50/70 dark:bg-slate-950/60 space-y-2"
                  >
                    <div className="flex items-center gap-2">
                      <input
                        type="text"
                        value={line.speaker}
                        onChange={(e) =>
                          setDialogueLines((prev) =>
                            prev.map((l) => (l.id === line.id ? { ...l, speaker: e.target.value } : l))
                          )
                        }
                        placeholder={`Pembicara ${idx + 1}`}
                        className="w-28 px-2.5 py-1.5 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 text-xs font-medium outline-none focus:border-sky-500"
                      />
                      <select
                        value={line.voice}
                        onChange={(e) =>
                          setDialogueLines((prev) =>
                            prev.map((l) => (l.id === line.id ? { ...l, voice: e.target.value } : l))
                          )
                        }
                        className="flex-1 min-w-0 px-2.5 py-1.5 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 text-xs outline-none focus:border-sky-500"
                      >
                        {GEMINI_VOICES.map((v) => (
                          <option key={v.id} value={v.id}>
                            {v.label}
                          </option>
                        ))}
                      </select>
                      {dialogueLines.length > 2 && (
                        <button
                          type="button"
                          onClick={() =>
                            setDialogueLines((prev) => prev.filter((l) => l.id !== line.id))
                          }
                          aria-label="Hapus baris dialog"
                          className="p-1.5 rounded-lg text-slate-400 hover:text-rose-500 hover:bg-rose-500/10 cursor-pointer"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      )}
                    </div>
                    <textarea
                      rows={2}
                      value={line.text}
                      onChange={(e) =>
                        setDialogueLines((prev) =>
                          prev.map((l) => (l.id === line.id ? { ...l, text: e.target.value } : l))
                        )
                      }
                      placeholder="Tulis kalimat dialog..."
                      className="w-full px-3 py-2 rounded-lg border border-slate-200 dark:border-slate-700 bg-white dark:bg-slate-900 text-xs sm:text-sm outline-none focus:border-sky-500 resize-none"
                    />
                  </div>
                ))}

                <button
                  type="button"
                  onClick={() =>
                    setDialogueLines((prev) => [
                      ...prev,
                      {
                        id: `d_${Date.now()}`,
                        speaker: prev.length % 2 === 0 ? 'Raka' : 'Sinta',
                        voice: prev.length % 2 === 0 ? 'Puck' : 'Kore',
                        style: 'Natural, ekspresif',
                        text: '',
                      },
                    ])
                  }
                  className="inline-flex items-center gap-1.5 text-xs font-medium text-sky-600 dark:text-sky-400 hover:underline cursor-pointer"
                >
                  <Plus className="w-3.5 h-3.5" />
                  <span>Tambah Baris Dialog</span>
                </button>
              </div>
            )}

            {errorMsg && (
              <div className="space-y-2 p-3 rounded-xl border border-rose-500/30 bg-rose-50 dark:bg-rose-950/30 text-xs text-rose-700 dark:text-rose-300 leading-relaxed">
                <div className="flex items-start gap-2">
                  <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                  <span>{errorMsg}</span>
                </div>
                <div className="flex flex-wrap gap-2 pl-6">
                  <button
                    type="button"
                    onClick={() => onOpenApiKeys(engine === 'kokoro' ? 'Hugging Face' : 'Gemini')}
                    className="px-2.5 py-1 rounded-lg bg-rose-600 hover:bg-rose-500 text-white font-medium cursor-pointer"
                  >
                    Atur Kunci API
                  </button>
                  {engine === 'kokoro' && (
                    <button
                      type="button"
                      onClick={() => {
                        setEngine('gemini-lite');
                        handleGenerate('gemini-lite');
                      }}
                      className="px-2.5 py-1 rounded-lg border border-rose-400/50 hover:bg-rose-500/10 font-medium cursor-pointer"
                    >
                      Pakai Gemini TTS
                    </button>
                  )}
                </div>
              </div>
            )}

            <button
              type="button"
              onClick={() => handleGenerate()}
              disabled={isLoading}
              className="w-full flex items-center justify-center gap-2 py-3 px-4 rounded-xl bg-sky-600 hover:bg-sky-500 disabled:opacity-60 text-white text-sm font-medium transition-colors cursor-pointer"
            >
              {isLoading ? (
                <>
                  <Loader2 className="w-4 h-4 animate-spin" />
                  <span>Menghasilkan Suara...</span>
                </>
              ) : engine === 'browser' && isSpeakingBrowser ? (
                <>
                  <Square className="w-4 h-4 fill-current" />
                  <span>Hentikan Suara Browser</span>
                </>
              ) : (
                <>
                  <Volume2 className="w-4 h-4" />
                  <span>{engine === 'browser' ? 'Putar Langsung (Gratis)' : 'Buat Suara AI'}</span>
                </>
              )}
            </button>
          </div>

          {/* Right: Audio Player & History */}
          <div className="lg:col-span-5 space-y-4">
            <div className="p-5 rounded-2xl border border-slate-200 dark:border-slate-800 panel-surface space-y-4">
              <div className="flex items-center justify-between gap-2">
                <h2 className="text-sm font-semibold font-display text-slate-900 dark:text-white">
                  Pemutar Audio
                </h2>
                {activeClip && (
                  <button
                    type="button"
                    onClick={() => handleDownloadClip(activeClip)}
                    className="inline-flex items-center gap-1.5 text-xs font-medium text-sky-600 dark:text-sky-400 hover:underline cursor-pointer"
                  >
                    <Download className="w-3.5 h-3.5" />
                    <span>Unduh</span>
                  </button>
                )}
              </div>

              <canvas
                ref={canvasRef}
                width={420}
                height={88}
                className="w-full h-22 rounded-xl bg-slate-100 dark:bg-slate-950/90 border border-slate-200/80 dark:border-slate-800/80"
              />

              <audio
                ref={audioRef}
                className="hidden"
                onEnded={() => setIsPlaying(false)}
                onPause={() => setIsPlaying(false)}
                onPlay={() => setIsPlaying(true)}
              />

              {activeClip ? (
                <div className="flex items-center gap-3">
                  <button
                    type="button"
                    onClick={handleTogglePlay}
                    className="w-10 h-10 rounded-xl bg-sky-600 hover:bg-sky-500 text-white flex items-center justify-center shrink-0 cursor-pointer transition-colors"
                    aria-label={isPlaying ? 'Jeda audio' : 'Putar audio'}
                  >
                    {isPlaying ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4 ml-0.5" />}
                  </button>
                  <div className="min-w-0 flex-1">
                    <p className="text-sm font-medium truncate text-slate-900 dark:text-white">
                      {activeClip.title}
                    </p>
                    <p className="text-xs text-slate-500 dark:text-slate-400 truncate">
                      {activeClip.engineLabel}
                    </p>
                  </div>
                </div>
              ) : (
                <p className="text-xs text-slate-500 dark:text-slate-400 leading-relaxed">
                  Belum ada audio yang dibuat. Tulis naskah di sebelah kiri lalu tekan Buat Suara AI untuk memutar dan mengunduh file audio.
                </p>
              )}
            </div>

            {/* Session History */}
            {clips.length > 0 && (
              <div className="p-4 rounded-2xl border border-slate-200 dark:border-slate-800 panel-surface space-y-2.5">
                <h3 className="text-xs font-semibold text-slate-500 dark:text-slate-400 tabular-nums">
                  Hasil Sesi Ini ({clips.length})
                </h3>
                <div className="space-y-1.5 max-h-56 overflow-y-auto">
                  {clips.map((clip) => (
                    <div
                      key={clip.id}
                      className={`flex items-center justify-between gap-2 p-2.5 rounded-xl transition-colors ${
                        clip.id === activeClip?.id
                          ? 'bg-sky-50 dark:bg-sky-950/30'
                          : 'hover:bg-slate-50 dark:hover:bg-slate-900/60'
                      }`}
                    >
                      <button
                        type="button"
                        onClick={() => playClip(clip)}
                        className="flex items-center gap-2.5 min-w-0 flex-1 text-left cursor-pointer"
                      >
                        <Play className="w-3.5 h-3.5 text-sky-600 dark:text-sky-400 shrink-0" />
                        <div className="min-w-0">
                          <p className="text-xs font-medium truncate text-slate-900 dark:text-slate-100">
                            {clip.title}
                          </p>
                          <p className="text-[11px] text-slate-500 dark:text-slate-400 truncate">
                            {clip.engineLabel}
                          </p>
                        </div>
                      </button>
                      <button
                        type="button"
                        onClick={() => handleDownloadClip(clip)}
                        title="Unduh audio"
                        className="p-1.5 rounded-lg text-slate-400 hover:text-sky-500 cursor-pointer shrink-0"
                      >
                        <Download className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </div>
        </div>

        {/* Open-Source TTS Catalog */}
        <section className="space-y-3 pt-2">
          <div className="flex flex-wrap items-baseline justify-between gap-2">
            <h2 className="text-base font-semibold font-display text-slate-950 dark:text-white">
              Rekomendasi Model Suara Open-Source Terbaik
            </h2>
            <span className="text-xs text-slate-500 dark:text-slate-400">
              Hasil riset lisensi &amp; kualitas terbaru
            </span>
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
            {OPEN_SOURCE_TTS_MODELS.map((m) => (
              <a
                key={m.id}
                href={m.repoUrl}
                target="_blank"
                rel="noopener noreferrer"
                className="group p-4 rounded-xl border border-slate-200 dark:border-slate-800 panel-surface hover:border-sky-500/60 transition-colors flex flex-col justify-between gap-2"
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
              </a>
            ))}
          </div>
        </section>
      </div>
    </div>
  );
}
