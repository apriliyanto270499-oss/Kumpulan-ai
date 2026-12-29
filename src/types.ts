export type ProviderId =
  | 'gemini'
  | 'groq'
  | 'openrouter'
  | 'nvidia'
  | 'cerebras'
  | 'sambanova'
  | 'github'
  | 'hf-chat'
  | 'deepseek'
  | 'openai'
  | 'anthropic'
  | 'xai'
  | 'perplexity'
  | 'mistral'
  | 'cohere'
  | 'qwen'
  | 'moonshot'
  | 'zhipu'
  | 'together'
  | 'fireworks'
  | 'siliconflow'
  | 'deepinfra'
  | 'hyperbolic'
  | 'novita'
  | 'nebius'
  | 'venice'
  | 'custom';

export interface MessagePart {
  type: 'text' | 'image' | 'document' | 'file' | 'audio' | 'video';
  text?: string;
  mime_type?: string;
  data?: string;
  name?: string;
  size?: number;
  textContent?: string;
}

export interface WebSource {
  url: string;
  title?: string;
}

export interface ParallelReply {
  provider: ProviderId;
  model: string;
  label: string;
  content: string;
  error?: string;
  streaming?: boolean;
  sources?: WebSource[];
}

export type ChatFolderId = 'umum' | 'kerja' | 'coding' | 'belajar' | 'konten';

export interface ChatMessage {
  id: string;
  role: 'user' | 'assistant' | 'system';
  content: string | MessagePart[];
  timestamp: number;
  provider?: ProviderId;
  model?: string;
  parallelReplies?: ParallelReply[];
  sources?: WebSource[];
  fallbackFrom?: string;
  isSummary?: boolean;
}

export interface ModelTarget {
  provider: ProviderId;
  model: string;
}

export interface ChatSession {
  id: string;
  title: string;
  model: string;
  provider: ProviderId;
  parallelMode?: boolean;
  selectedTargets?: ModelTarget[];
  systemInstruction?: string;
  folder?: ChatFolderId;
  messages: ChatMessage[];
  createdAt: number;
  updatedAt: number;
}

export interface Attachment {
  id: string;
  name: string;
  type: 'image' | 'document' | 'file' | 'audio' | 'video';
  mimeType: string;
  data: string;
  textContent?: string;
  size: number;
}

export type AppView = 'chat' | 'image' | 'voice' | 'animation';

export interface UserProfile {
  name: string;
  role: string;
  language: string;
  tone: string;
  extraNotes: string;
}

export const DEFAULT_USER_PROFILE: UserProfile = {
  name: '',
  role: '',
  language: 'Bahasa Indonesia',
  tone: 'Jelas, ringkas, dan praktis',
  extraNotes: '',
};

export const CHAT_FOLDERS: { id: ChatFolderId; label: string }[] = [
  { id: 'umum', label: 'Umum' },
  { id: 'kerja', label: 'Kerja' },
  { id: 'coding', label: 'Coding' },
  { id: 'belajar', label: 'Belajar' },
  { id: 'konten', label: 'Konten' },
];

export interface PromptTemplate {
  id: string;
  category: 'Dokumen & Riset' | 'Coding' | 'Konten & Kreatif' | 'Produktivitas';
  title: string;
  desc: string;
  prompt: string;
}

export const PROMPT_TEMPLATES: PromptTemplate[] = [
  {
    id: 'ringkas-dok',
    category: 'Dokumen & Riset',
    title: 'Ringkas Dokumen Lengkap',
    desc: 'Ekstrak inti sari, poin penting, dan tindak lanjut dari file PDF/dokumen.',
    prompt:
      'Ringkas dokumen yang saya lampirkan menjadi: (1) Inti utama dalam 2 kalimat, (2) 5 poin penting, (3) Angka/tanggal penting, dan (4) Rekomendasi tindak lanjut.',
  },
  {
    id: 'cek-kontrak',
    category: 'Dokumen & Riset',
    title: 'Periksa Risiko Perjanjian',
    desc: 'Identifikasi klausul penting, kewajiban, dan potensi risiko dalam dokumen.',
    prompt:
      'Tinjau isi dokumen ini. Sebutkan kewajiban utama kedua pihak, batas waktu penting, dan potensi risiko atau klausul yang perlu saya perhatikan.',
  },
  {
    id: 'analisis-data',
    category: 'Dokumen & Riset',
    title: 'Analisis Tabel CSV / JSON',
    desc: 'Cari tren, anomali, dan ringkasan statistik dari data lampiran.',
    prompt:
      'Analisis file data ini. Jelaskan struktur kolom, ringkasan statistik utama, temuan tren paling menarik, serta 3 saran keputusan berbasis data.',
  },
  {
    id: 'debug-kode',
    category: 'Coding',
    title: 'Perbaiki Bug & Jelaskan',
    desc: 'Temukan penyebab error dan berikan perbaikan kode yang bersih.',
    prompt:
      'Periksa kode berikut, jelaskan penyebab bug atau kelemahannya secara ringkas, lalu tuliskan versi perbaikan lengkap yang aman dan mudah dibaca.',
  },
  {
    id: 'ui-preview',
    category: 'Coding',
    title: 'Buat Halaman Web (HTML)',
    desc: 'Menghasilkan kode HTML + Tailwind yang bisa langsung dipratinjau.',
    prompt:
      'Buatkan satu file HTML lengkap (dengan Tailwind CDN) untuk landing page produk teknologi minimalis yang responsif, modern, dan mendukung tampilan bersih. Berikan dalam satu blok kode ```html.',
  },
  {
    id: 'review-arsitektur',
    category: 'Coding',
    title: 'Tinjau Arsitektur & Performa',
    desc: 'Saran optimasi kecepatan, keamanan, dan struktur file proyek.',
    prompt:
      'Berikan ulasan teknis terhadap kode atau desain sistem ini dari sisi performa, kemudahan perawatan, keamanan dasar, dan langkah perbaikan paling berdampak.',
  },
  {
    id: 'caption-sosmed',
    category: 'Konten & Kreatif',
    title: 'Tulis Caption & Hook Menarik',
    desc: 'Buat 3 variasi caption untuk Instagram, TikTok, atau LinkedIn.',
    prompt:
      'Buatkan 3 variasi caption singkat yang menarik (gaya santai, profesional, dan storytelling) beserta hook pembuka dan 5 hashtag relevan untuk topik: [isi topik di sini].',
  },
  {
    id: 'naskah-podcast',
    category: 'Konten & Kreatif',
    title: 'Naskah Dialog 2 Pembicara',
    desc: 'Siap dikirim langsung ke Studio Suara AI (mode Podcast).',
    prompt:
      'Tuliskan naskah dialog podcast santai berdurasi sekitar 1 menit antara Pembicara A dan Pembicara B membahas topik: [isi topik di sini].',
  },
  {
    id: 'email-profesional',
    category: 'Produktivitas',
    title: 'Tulis Email Profesional',
    desc: 'Susun email rapi, sopan, dan langsung ke inti persoalan.',
    prompt:
      'Buatkan draf email profesional namun tetap ramah kepada [tujuan penerima] mengenai [perihal], lengkap dengan pilihan subjek email yang jelas.',
  },
  {
    id: 'rencana-belajar',
    category: 'Produktivitas',
    title: 'Rencana Belajar 7 Hari',
    desc: 'Ubah topik sulit menjadi panduan belajar harian yang realistis.',
    prompt:
      'Buatkan jadwal belajar 7 hari (30–45 menit per hari) untuk menguasai dasar [isi topik], lengkap dengan latihan praktik kecil setiap harinya.',
  },
];

export interface ApiKeysState {
  gemini: string;
  groq: string;
  openai: string;
  anthropic: string;
  deepseek: string;
  huggingface: string;
  customKey: string;
  customEndpoint: string;
  customModel: string;
  extraKeys?: Record<string, string>;
}

export interface ProviderModel {
  id: string;
  name: string;
  desc: string;
  supportsVision?: boolean;
  supportsFiles?: boolean;
  isOpenWeightsUncensored?: boolean;
}

export interface ProviderConfig {
  id: ProviderId;
  name: string;
  shortName: string;
  description: string;
  category: 'free' | 'paid' | 'custom';
  tierLabel: string;
  baseUrl?: string;
  placeholder: string;
  getKeyUrl: string;
  getKeyLabel: string;
  steps: string[];
  models: ProviderModel[];
  usesSharedKey?: 'huggingface';
  supportsUncensored?: boolean;
}

export const DEFAULT_API_KEYS: ApiKeysState = {
  gemini: '',
  groq: '',
  openai: '',
  anthropic: '',
  deepseek: '',
  huggingface: '',
  customKey: '',
  customEndpoint: 'https://openrouter.ai/api/v1',
  customModel: 'openrouter/free',
  extraKeys: {},
};

export interface MediaProviderConfig {
  id: 'huggingface';
  name: string;
  shortName: string;
  description: string;
  tierLabel: string;
  placeholder: string;
  getKeyUrl: string;
  getKeyLabel: string;
  steps: string[];
}

export const HF_PROVIDER_CONFIG: MediaProviderConfig = {
  id: 'huggingface',
  name: 'Hugging Face (Media & Open-Source)',
  shortName: 'Hugging Face',
  description:
    'Satu token gratis untuk Chat open-source, Suara (Kokoro-82M), dan Video/Animasi (Wan 2.2, LTX-Video, CogVideoX, HunyuanVideo).',
  tierLabel: 'Token gratis · Multi-modal',
  placeholder: 'hf_...',
  getKeyUrl: 'https://huggingface.co/settings/tokens',
  getKeyLabel: 'Ambil Token Gratis',
  steps: [
    'Buat akun gratis di huggingface.co lalu buka Settings → Access Tokens.',
    'Klik "Create new token", pilih tipe Fine-grained.',
    'Aktifkan izin "Make calls to Inference Providers", salin token hf_..., lalu tempel di sini.',
  ],
};

export interface OpenSourceMediaModel {
  id: string;
  name: string;
  developer: string;
  license: string;
  highlight: string;
  repoUrl: string;
  vramNote?: string;
}

export const OPEN_SOURCE_TTS_MODELS: OpenSourceMediaModel[] = [
  {
    id: 'hexgrad/Kokoro-82M',
    name: 'Kokoro-82M',
    developer: 'hexgrad',
    license: 'Apache-2.0',
    highlight: 'Suara sangat natural hanya 82M parameter, cepat bahkan di CPU, 50+ preset suara.',
    repoUrl: 'https://huggingface.co/hexgrad/Kokoro-82M',
  },
  {
    id: 'Qwen/Qwen3-TTS',
    name: 'Qwen3-TTS',
    developer: 'Alibaba',
    license: 'Apache-2.0',
    highlight: 'Ukuran 0.6B/1.7B, mendukung voice cloning dari klip 3 detik lintas ~10 bahasa.',
    repoUrl: 'https://huggingface.co/Qwen',
  },
  {
    id: 'rhasspy/piper',
    name: 'Piper TTS',
    developer: 'Rhasspy',
    license: 'GPL-3.0',
    highlight: 'Sangat ringan dan offline (ONNX Runtime), ideal untuk perangkat spesifikasi rendah.',
    repoUrl: 'https://github.com/rhasspy/piper',
  },
  {
    id: 'SWivid/F5-TTS',
    name: 'F5-TTS',
    developer: 'SWivid',
    license: 'CC-BY-NC-4.0',
    highlight: 'Flow-matching realistis untuk kloning suara ekspresif (non-komersial).',
    repoUrl: 'https://github.com/SWivid/F5-TTS',
  },
];

export const OPEN_SOURCE_VIDEO_MODELS: OpenSourceMediaModel[] = [
  {
    id: 'Wan-AI/Wan2.2-TI2V-5B',
    name: 'Wan 2.2 TI2V (5B)',
    developer: 'Alibaba',
    license: 'Apache-2.0',
    highlight: 'Kualitas visual dan fisika terbaik di kelas open-source, mendukung teks & gambar ke video.',
    repoUrl: 'https://huggingface.co/Wan-AI/Wan2.2-TI2V-5B',
    vramNote: '16–24 GB VRAM (lokal)',
  },
  {
    id: 'Lightricks/LTX-Video',
    name: 'LTX-Video',
    developer: 'Lightricks',
    license: 'LTX Community',
    highlight: 'Generasi sangat cepat mendekati real-time, ramah GPU konsumer dan mendukung kontrol pose/depth.',
    repoUrl: 'https://huggingface.co/Lightricks/LTX-Video',
    vramNote: '12–24 GB VRAM (lokal)',
  },
  {
    id: 'THUDM/CogVideoX-5b',
    name: 'CogVideoX-5B',
    developer: 'Zhipu AI',
    license: 'Apache-2.0',
    highlight: 'Sangat baik untuk alur cerita naratif dan integrasi mudah dengan Diffusers.',
    repoUrl: 'https://huggingface.co/THUDM/CogVideoX-5b',
    vramNote: '12–16 GB VRAM (lokal)',
  },
  {
    id: 'tencent/HunyuanVideo',
    name: 'HunyuanVideo',
    developer: 'Tencent',
    license: 'Hunyuan Community',
    highlight: 'Gerakan sinematik halus dan akurasi tinggi terhadap prompt teks kompleks.',
    repoUrl: 'https://huggingface.co/tencent/HunyuanVideo',
    vramNote: '14–24 GB VRAM (lokal)',
  },
];

export const OPEN_SOURCE_IMAGE_MODELS: OpenSourceMediaModel[] = [
  {
    id: 'black-forest-labs/FLUX.1-schnell',
    name: 'FLUX.1 Schnell',
    developer: 'Black Forest Labs',
    license: 'Apache-2.0',
    highlight: 'Sangat cepat (1–4 langkah), detail tajam, komposisi realistis dan ilustrasi modern.',
    repoUrl: 'https://huggingface.co/black-forest-labs/FLUX.1-schnell',
  },
  {
    id: 'stabilityai/stable-diffusion-xl-base-1.0',
    name: 'Stable Diffusion XL',
    developer: 'Stability AI',
    license: 'OpenRAIL++',
    highlight: 'Model gambar open-source klasik yang serba bisa untuk foto, seni konsep, dan desain.',
    repoUrl: 'https://huggingface.co/stabilityai/stable-diffusion-xl-base-1.0',
  },
  {
    id: 'black-forest-labs/FLUX.1-dev',
    name: 'FLUX.1 Dev',
    developer: 'Black Forest Labs',
    license: 'Non-Commercial',
    highlight: 'Akurasi prompt dan pencahayaan studio lebih tinggi untuk hasil kreatif mendalam.',
    repoUrl: 'https://huggingface.co/black-forest-labs/FLUX.1-dev',
  },
];

export interface OpenSourceRepo {
  name: string;
  author: string;
  url: string;
  summary: string;
  command?: string;
}

export const OPEN_SOURCE_UNCENSORED_REPOS: OpenSourceRepo[] = [
  {
    name: 'Heretic',
    author: 'p-e-w/heretic (GitHub)',
    url: 'https://github.com/p-e-w/heretic',
    summary: 'Toolkit Python open-source untuk abliteration otomatis (mengurangi vektor penolakan pada model open-weights tanpa training ulang).',
  },
  {
    name: 'Ollama',
    author: 'ollama/ollama (GitHub)',
    url: 'https://github.com/ollama/ollama',
    summary: 'Jalankan model open-weights uncensored secara offline & privat di komputer Anda dengan API kompatibel OpenAI.',
    command: 'ollama run dolphin3',
  },
  {
    name: 'llama.cpp',
    author: 'ggml-org/llama.cpp (GitHub)',
    url: 'https://github.com/ggml-org/llama.cpp',
    summary: 'Engine inferensi C/C++ ringan untuk menjalankan file GGUF model uncensored di CPU maupun GPU konsumer.',
  },
  {
    name: 'huihui-ai (Abliterated)',
    author: 'huggingface.co/huihui-ai',
    url: 'https://huggingface.co/huihui-ai',
    summary: 'Koleksi model open-weights abliterated (Qwen, Gemma, Llama, DeepSeek) yang siap dijalankan via Ollama.',
    command: 'ollama run huihui_ai/Hermes-3-Llama-3.2-abliterated',
  },
  {
    name: 'Dolphin (dphn)',
    author: 'huggingface.co/dphn',
    url: 'https://huggingface.co/dphn',
    summary: 'Fine-tune open-weights populer (Dolphin 3.0 & Venice Edition) yang minim penolakan untuk fiksi kreatif, kode, dan riset.',
  },
];

// 27 Verified AI Providers (including Venice AI & open-weights uncensored options)
export const AI_PROVIDERS: ProviderConfig[] = [
  // --- GRATIS & TRIAL POPULER ---
  {
    id: 'gemini',
    name: 'Google Gemini',
    shortName: 'Gemini',
    description: 'Analisis foto, PDF, dokumen, audio, dan video langsung. Kunci bawaan aktif gratis.',
    category: 'free',
    tierLabel: 'Gratis bawaan',
    placeholder: 'Opsional — kosongkan untuk pakai kunci bawaan',
    getKeyUrl: 'https://aistudio.google.com/apikey',
    getKeyLabel: 'Ambil Key Gratis',
    steps: [
      'Tidak wajib diisi — Gemini bawaan sudah aktif otomatis.',
      'Buka Google AI Studio jika ingin memakai kuota pribadi.',
      'Klik "Create API key", lalu tempel di kolom bawah.',
    ],
    models: [
      { id: 'gemini-helium', name: 'Gemini Helium', desc: 'Cepat, cerdas, dan kuat untuk foto & dokumen', supportsVision: true, supportsFiles: true },
      { id: 'gemini-3.5-flash-lite', name: 'Gemini 3.5 Flash Lite', desc: 'Super ringan dan responsif untuk tugas harian', supportsVision: true, supportsFiles: true },
    ],
  },
  {
    id: 'openrouter',
    name: 'OpenRouter',
    shortName: 'OpenRouter',
    description: 'Satu kunci untuk puluhan model AI gratis (:free) & premium. Ada router otomatis gratis.',
    category: 'free',
    tierLabel: 'Ada tier gratis',
    baseUrl: 'https://openrouter.ai/api/v1',
    placeholder: 'sk-or-v1-...',
    getKeyUrl: 'https://openrouter.ai/keys',
    getKeyLabel: 'Ambil Key Gratis',
    steps: [
      'Masuk ke openrouter.ai menggunakan akun Google atau GitHub.',
      'Buka menu Keys → Create Key.',
      'Tempel kunci sk-or-v1-... untuk akses puluhan model gratis.',
    ],
    supportsUncensored: true,
    models: [
      { id: 'openrouter/free', name: 'OpenRouter Auto Free', desc: 'Otomatis memilih model gratis terbaik yang aktif', supportsVision: true, supportsFiles: true },
      { id: 'cognitivecomputations/dolphin-mistral-24b-venice-edition:free', name: 'Dolphin Mistral 24B Venice (Free)', desc: 'Model open-weights minim sensor untuk penulisan kreatif & diskusi terbuka', supportsFiles: true, isOpenWeightsUncensored: true },
      { id: 'nvidia/nemotron-nano-9b-v2:free', name: 'Nemotron Nano (Free)', desc: 'Cepat & ringan dari NVIDIA tanpa biaya', supportsFiles: true },
      { id: 'google/gemma-3-27b-it:free', name: 'Gemma 3 27B (Free)', desc: 'Model open-weight Google dengan vision', supportsVision: true, supportsFiles: true },
    ],
  },
  {
    id: 'venice',
    name: 'Venice AI (Uncensored)',
    shortName: 'Venice',
    description: 'Platform privat berfokus pada model open-weights tanpa filter ketat (uncensored) dan tanpa penyimpanan log.',
    category: 'paid',
    tierLabel: 'Open-weights · Privat',
    baseUrl: 'https://api.venice.ai/api/v1',
    placeholder: 'Masukkan API key Venice...',
    getKeyUrl: 'https://venice.ai/settings/api',
    getKeyLabel: 'Buka Venice API',
    supportsUncensored: true,
    steps: [
      'Daftar akun di venice.ai lalu buka Settings → API.',
      'Buat API Key baru untuk akses endpoint kompatibel OpenAI.',
      'Tempel kunci di kolom bawah dan pilih model Venice Uncensored.',
    ],
    models: [
      { id: 'venice-uncensored-1-2', name: 'Venice Uncensored 1.2', desc: 'Model open-weights minim penolakan untuk riset & fiksi kreatif', supportsFiles: true, isOpenWeightsUncensored: true },
      { id: 'llama-3.3-70b', name: 'Llama 3.3 70B (Venice)', desc: 'Model besar open-source privat dan serba bisa', supportsFiles: true, isOpenWeightsUncensored: true },
    ],
  },
  {
    id: 'groq',
    name: 'Groq Cloud',
    shortName: 'Groq',
    description: 'Inferensi super cepat dengan kuota gratis harian untuk Llama & model open-source.',
    category: 'free',
    tierLabel: 'Ada tier gratis',
    baseUrl: 'https://api.groq.com/openai/v1',
    placeholder: 'gsk_...',
    getKeyUrl: 'https://console.groq.com/keys',
    getKeyLabel: 'Ambil Key Gratis',
    steps: [
      'Masuk ke Groq Console menggunakan akun Google atau GitHub.',
      'Pilih menu API Keys lalu klik "Create API Key".',
      'Salin dan tempel kunci berawalan gsk_ ke sini.',
    ],
    models: [
      { id: 'llama-3.3-70b-versatile', name: 'Llama 3.3 70B', desc: 'Open-source serba bisa dan super cepat', supportsFiles: true },
      { id: 'openai/gpt-oss-120b', name: 'GPT-OSS 120B', desc: 'Model open-weight besar dan sangat cerdas di Groq', supportsFiles: true },
      { id: 'openai/gpt-oss-20b', name: 'GPT-OSS 20B', desc: 'Cepat, akurat, dan ringan di Groq', supportsFiles: true },
      { id: 'llama-3.1-8b-instant', name: 'Llama 3.1 8B Instant', desc: 'Respons instan untuk chat dan ringkasan', supportsFiles: true },
    ],
  },
  {
    id: 'nvidia',
    name: 'NVIDIA NIM',
    shortName: 'NVIDIA',
    description: 'Akses trial developer gratis ke model Nemotron, Llama, DeepSeek, dan visi dari NVIDIA.',
    category: 'free',
    tierLabel: 'Trial gratis',
    baseUrl: 'https://integrate.api.nvidia.com/v1',
    placeholder: 'nvapi-...',
    getKeyUrl: 'https://build.nvidia.com/',
    getKeyLabel: 'Ambil Key Trial',
    steps: [
      'Daftar gratis di build.nvidia.com.',
      'Pilih model apa saja lalu klik "Get API Key".',
      'Salin kunci nvapi-... dan tempel di kolom bawah.',
    ],
    models: [
      { id: 'meta/llama-3.3-70b-instruct', name: 'Llama 3.3 70B (NIM)', desc: 'Cepat & stabil di infrastruktur GPU NVIDIA', supportsFiles: true },
      { id: 'nvidia/llama-3.1-nemotron-70b-instruct', name: 'Nemotron 70B', desc: 'Penalaran dan instruksi akurat dari NVIDIA', supportsFiles: true },
    ],
  },
  {
    id: 'cerebras',
    name: 'Cerebras',
    shortName: 'Cerebras',
    description: 'Kecepatan token ekstrem dengan chip Wafer-Scale, tersedia tier gratis developer.',
    category: 'free',
    tierLabel: 'Ada tier gratis',
    baseUrl: 'https://api.cerebras.ai/v1',
    placeholder: 'csk-...',
    getKeyUrl: 'https://cloud.cerebras.ai/',
    getKeyLabel: 'Ambil Key Gratis',
    steps: [
      'Daftar di cloud.cerebras.ai.',
      'Buat API Key baru di dashboard developer.',
      'Tempel kunci berawalan csk- di bawah ini.',
    ],
    models: [
      { id: 'llama3.1-8b', name: 'Llama 3.1 8B (Cerebras)', desc: 'Hingga ribuan token per detik', supportsFiles: true },
      { id: 'llama-3.3-70b', name: 'Llama 3.3 70B (Cerebras)', desc: 'Model besar dengan kecepatan luar biasa', supportsFiles: true },
    ],
  },
  {
    id: 'sambanova',
    name: 'SambaNova Cloud',
    shortName: 'SambaNova',
    description: 'Akses trial gratis berkecepatan tinggi untuk model open-weight besar (Llama, DeepSeek).',
    category: 'free',
    tierLabel: 'Trial gratis',
    baseUrl: 'https://api.sambanova.ai/v1',
    placeholder: 'Masukkan API key SambaNova...',
    getKeyUrl: 'https://cloud.sambanova.ai/',
    getKeyLabel: 'Ambil Key Gratis',
    steps: [
      'Login ke cloud.sambanova.ai.',
      'Buka menu API Keys dan buat kunci baru.',
      'Tempel kunci tersebut di kolom di bawah.',
    ],
    models: [
      { id: 'Meta-Llama-3.3-70B-Instruct', name: 'Llama 3.3 70B (Samba)', desc: 'Inferensi sangat cepat dan responsif', supportsFiles: true },
      { id: 'DeepSeek-R1', name: 'DeepSeek R1 (Samba)', desc: 'Penalaran mendalam berkecepatan tinggi', supportsFiles: true },
    ],
  },
  {
    id: 'github',
    name: 'GitHub Models',
    shortName: 'GitHub AI',
    description: 'Gratis untuk developer menggunakan GitHub Personal Access Token (akses GPT-4o, Llama, Phi).',
    category: 'free',
    tierLabel: 'Gratis developer',
    baseUrl: 'https://models.inference.ai.azure.com',
    placeholder: 'ghp_... atau github_pat_...',
    getKeyUrl: 'https://github.com/settings/tokens',
    getKeyLabel: 'Buat Token GitHub',
    steps: [
      'Buka github.com/settings/tokens dan buat token baru.',
      'Aktifkan izin read untuk GitHub Models jika memakai Fine-grained token.',
      'Tempel token ghp_... atau github_pat_... di bawah.',
    ],
    models: [
      { id: 'gpt-4o-mini', name: 'GPT-4o Mini (GitHub)', desc: 'Akses cepat via kuota GitHub Models', supportsVision: true, supportsFiles: true },
      { id: 'Meta-Llama-3.3-70B-Instruct', name: 'Llama 3.3 70B (GitHub)', desc: 'Open-source kuat via token GitHub', supportsFiles: true },
    ],
  },
  {
    id: 'hf-chat',
    name: 'Hugging Face Chat',
    shortName: 'HF Chat',
    description: 'Pakai token Hugging Face yang sama untuk ribuan model open-source (Llama, Qwen, DeepSeek).',
    category: 'free',
    tierLabel: 'Gratis / kredit',
    baseUrl: 'https://router.huggingface.co/v1',
    placeholder: 'hf_... (sinkron dengan kartu Hugging Face)',
    getKeyUrl: 'https://huggingface.co/settings/tokens',
    getKeyLabel: 'Ambil Token HF',
    usesSharedKey: 'huggingface',
    steps: [
      'Gunakan token hf_... dari Hugging Face dengan izin Inference Providers.',
      'Token otomatis tersinkron dengan Studio Suara (Kokoro-82M) & Video.',
    ],
    models: [
      { id: 'Qwen/Qwen2.5-72B-Instruct', name: 'Qwen 2.5 72B (HF)', desc: 'Sangat kuat untuk multibahasa & coding', supportsFiles: true },
      { id: 'meta-llama/Llama-3.3-70B-Instruct', name: 'Llama 3.3 70B (HF)', desc: 'Model open-weight andalan komunitas', supportsFiles: true },
    ],
  },
  {
    id: 'mistral',
    name: 'Mistral AI',
    shortName: 'Mistral',
    description: 'Model AI Eropa unggulan untuk coding (Codestral), ringkasan, dan chat multibahasa.',
    category: 'free',
    tierLabel: 'Ada tier gratis',
    baseUrl: 'https://api.mistral.ai/v1',
    placeholder: 'Masukkan API key Mistral...',
    getKeyUrl: 'https://console.mistral.ai/api-keys/',
    getKeyLabel: 'Ambil Key Gratis',
    steps: [
      'Daftar di console.mistral.ai dan aktifkan paket Experiment gratis.',
      'Buat kunci di menu API Keys.',
      'Tempel kunci tersebut di kolom di bawah.',
    ],
    models: [
      { id: 'mistral-small-latest', name: 'Mistral Small', desc: 'Cepat, efisien, dan akurat untuk tugas harian', supportsFiles: true },
      { id: 'codestral-latest', name: 'Codestral', desc: 'Dirancang khusus untuk pemrograman & debugging', supportsFiles: true },
    ],
  },
  {
    id: 'cohere',
    name: 'Cohere',
    shortName: 'Cohere',
    description: 'Kuat untuk analisis dokumen panjang, RAG, dan bahasa global (ada trial key gratis).',
    category: 'free',
    tierLabel: 'Trial gratis',
    baseUrl: 'https://api.cohere.ai/compatibility/v1',
    placeholder: 'Masukkan Trial/Production key Cohere...',
    getKeyUrl: 'https://dashboard.cohere.com/api-keys',
    getKeyLabel: 'Ambil Trial Key',
    steps: [
      'Masuk ke dashboard.cohere.com.',
      'Salin Trial API Key yang dibuat otomatis.',
      'Tempel di kolom bawah dan uji koneksi.',
    ],
    models: [
      { id: 'command-r-plus-08-2024', name: 'Command R+', desc: 'Analis dokumen panjang & multibahasa', supportsFiles: true },
      { id: 'command-r-08-2024', name: 'Command R', desc: 'Cepat dan hemat untuk ringkasan teks', supportsFiles: true },
    ],
  },
  {
    id: 'siliconflow',
    name: 'SiliconFlow',
    shortName: 'SiliconFlow',
    description: 'Platform inferensi cepat dengan beberapa model Qwen, DeepSeek, dan GLM berkuota gratis.',
    category: 'free',
    tierLabel: 'Ada tier gratis',
    baseUrl: 'https://api.siliconflow.com/v1',
    placeholder: 'sk-...',
    getKeyUrl: 'https://siliconflow.com/',
    getKeyLabel: 'Buka Dashboard',
    steps: [
      'Buat akun di siliconflow.com.',
      'Buka API Keys dan buat kunci baru.',
      'Tempel kunci sk-... di bawah.',
    ],
    models: [
      { id: 'Qwen/Qwen2.5-7B-Instruct', name: 'Qwen 2.5 7B (SF)', desc: 'Ringan, cepat, dan ramah kuota', supportsFiles: true },
      { id: 'deepseek-ai/DeepSeek-V3', name: 'DeepSeek V3 (SF)', desc: 'Kuat untuk logika dan kode', supportsFiles: true },
    ],
  },

  // --- MODEL POPULER & CLOUD INFERENSI ---
  {
    id: 'deepseek',
    name: 'DeepSeek',
    shortName: 'DeepSeek',
    description: 'Kuat untuk pemrograman, matematika, dan analisis logika mendalam.',
    category: 'paid',
    tierLabel: 'Perlu key',
    baseUrl: 'https://api.deepseek.com',
    placeholder: 'sk-...',
    getKeyUrl: 'https://platform.deepseek.com/api_keys',
    getKeyLabel: 'Buka Platform',
    steps: [
      'Login ke DeepSeek Platform dan buka menu API Keys.',
      'Buat kunci baru dan pastikan saldo tersedia.',
      'Tempel kunci berawalan sk- ke kolom di bawah.',
    ],
    models: [
      { id: 'deepseek-chat', name: 'DeepSeek V3', desc: 'Chat cepat, coding, dan analisis dokumen teks', supportsFiles: true },
      { id: 'deepseek-reasoner', name: 'DeepSeek R1', desc: 'Penalaran bertahap untuk masalah kompleks', supportsFiles: true },
    ],
  },
  {
    id: 'openai',
    name: 'OpenAI GPT',
    shortName: 'OpenAI',
    description: 'Model GPT populer dengan dukungan analisis gambar dan file teks/kode.',
    category: 'paid',
    tierLabel: 'Perlu key',
    baseUrl: 'https://api.openai.com/v1',
    placeholder: 'sk-...',
    getKeyUrl: 'https://platform.openai.com/api-keys',
    getKeyLabel: 'Buka Dashboard',
    steps: [
      'Masuk ke OpenAI Platform → API Keys.',
      'Klik "Create new secret key".',
      'Tempel kunci ke sini untuk langsung digunakan.',
    ],
    models: [
      { id: 'gpt-4o', name: 'GPT-4o', desc: 'Multimodal unggulan untuk foto & dokumen', supportsVision: true, supportsFiles: true },
      { id: 'gpt-4o-mini', name: 'GPT-4o Mini', desc: 'Cepat, hemat biaya, dan akurat', supportsVision: true, supportsFiles: true },
    ],
  },
  {
    id: 'anthropic',
    name: 'Anthropic Claude',
    shortName: 'Claude',
    description: 'Sangat baik untuk penulisan alami, analisis PDF panjang, dan arsitektur kode.',
    category: 'paid',
    tierLabel: 'Perlu key',
    placeholder: 'sk-ant-...',
    getKeyUrl: 'https://console.anthropic.com/settings/keys',
    getKeyLabel: 'Buka Console',
    steps: [
      'Masuk ke Anthropic Console → API Keys.',
      'Buat kunci baru berawalan sk-ant-.',
      'Tempel di kolom bawah dan klik Tes Koneksi.',
    ],
    models: [
      { id: 'claude-3-5-sonnet-20241022', name: 'Claude 3.5 Sonnet', desc: 'Seimbang untuk coding, PDF & analisis gambar', supportsVision: true, supportsFiles: true },
      { id: 'claude-3-5-haiku-20241022', name: 'Claude 3.5 Haiku', desc: 'Sangat cepat untuk tugas ringan & teks', supportsVision: true, supportsFiles: true },
    ],
  },
  {
    id: 'xai',
    name: 'xAI (Grok)',
    shortName: 'Grok',
    description: 'Model Grok dari xAI dengan penalaran tajam dan konteks besar.',
    category: 'paid',
    tierLabel: 'Perlu key',
    baseUrl: 'https://api.x.ai/v1',
    placeholder: 'xai-...',
    getKeyUrl: 'https://console.x.ai/',
    getKeyLabel: 'Buka Console xAI',
    steps: [
      'Masuk ke console.x.ai.',
      'Buka API Keys lalu buat kunci baru berawalan xai-.',
      'Tempel kunci di kolom bawah.',
    ],
    models: [
      { id: 'grok-2-latest', name: 'Grok 2', desc: 'Analisis cerdas, cepat, dan lugas', supportsFiles: true },
      { id: 'grok-2-vision-1212', name: 'Grok 2 Vision', desc: 'Mendukung analisis foto dan screenshot', supportsVision: true, supportsFiles: true },
    ],
  },
  {
    id: 'perplexity',
    name: 'Perplexity AI',
    shortName: 'Perplexity',
    description: 'Model Sonar yang terhubung langsung ke pencarian web real-time untuk fakta terbaru.',
    category: 'paid',
    tierLabel: 'Web search AI',
    baseUrl: 'https://api.perplexity.ai',
    placeholder: 'pplx-...',
    getKeyUrl: 'https://www.perplexity.ai/settings/api',
    getKeyLabel: 'Buka Settings API',
    steps: [
      'Masuk ke perplexity.ai/settings/api.',
      'Generate API key berawalan pplx-.',
      'Tempel di sini untuk tanya jawab berbasis web.',
    ],
    models: [
      { id: 'sonar', name: 'Sonar Online', desc: 'Jawaban cepat lengkap dengan informasi terkini', supportsFiles: true },
      { id: 'sonar-pro', name: 'Sonar Pro', desc: 'Riset mendalam multi-sumber dari web', supportsFiles: true },
    ],
  },
  {
    id: 'qwen',
    name: 'Alibaba Qwen (DashScope)',
    shortName: 'Qwen',
    description: 'Seri Qwen resmi Alibaba yang sangat kuat dalam Bahasa Indonesia, coding, dan matematika.',
    category: 'paid',
    tierLabel: 'Kredit awal',
    baseUrl: 'https://dashscope-intl.aliyuncs.com/compatible-mode/v1',
    placeholder: 'sk-...',
    getKeyUrl: 'https://bailian.console.aliyun.com/',
    getKeyLabel: 'Buka Model Studio',
    steps: [
      'Masuk ke Alibaba Cloud Model Studio (international).',
      'Buat API Key di menu DashScope.',
      'Tempel kunci sk-... di kolom bawah.',
    ],
    models: [
      { id: 'qwen-plus', name: 'Qwen Plus', desc: 'Seimbang, cepat, dan kuat multibahasa', supportsFiles: true },
      { id: 'qwen-turbo', name: 'Qwen Turbo', desc: 'Super cepat dan hemat biaya', supportsFiles: true },
    ],
  },
  {
    id: 'moonshot',
    name: 'Moonshot AI (Kimi)',
    shortName: 'Kimi',
    description: 'Terkenal dengan kemampuan membaca dokumen sangat panjang dan konteks luas.',
    category: 'paid',
    tierLabel: 'Perlu key',
    baseUrl: 'https://api.moonshot.ai/v1',
    placeholder: 'sk-...',
    getKeyUrl: 'https://platform.moonshot.ai/',
    getKeyLabel: 'Buka Platform Kimi',
    steps: [
      'Masuk ke platform.moonshot.ai.',
      'Buat API Key di dashboard developer.',
      'Tempel kunci di kolom bawah.',
    ],
    models: [
      { id: 'moonshot-v1-8k', name: 'Kimi 8K', desc: 'Cepat untuk obrolan dan analisis ringan', supportsFiles: true },
      { id: 'moonshot-v1-32k', name: 'Kimi 32K', desc: 'Ideal untuk dokumen panjang & rangkuman', supportsFiles: true },
    ],
  },
  {
    id: 'zhipu',
    name: 'Zhipu AI (GLM)',
    shortName: 'GLM',
    description: 'Keluarga model GLM (termasuk varian Flash yang ringan) untuk chat dan coding.',
    category: 'free',
    tierLabel: 'Ada varian gratis',
    baseUrl: 'https://open.bigmodel.cn/api/paas/v4',
    placeholder: 'Masukkan API key Zhipu GLM...',
    getKeyUrl: 'https://open.bigmodel.cn/',
    getKeyLabel: 'Buka Open BigModel',
    steps: [
      'Daftar di open.bigmodel.cn.',
      'Buat API Key di menu konsol.',
      'Tempel di kolom bawah (GLM-4-Flash sering tersedia gratis).',
    ],
    models: [
      { id: 'glm-4-flash', name: 'GLM-4 Flash', desc: 'Cepat dan hemat untuk tugas harian', supportsFiles: true },
      { id: 'glm-4-plus', name: 'GLM-4 Plus', desc: 'Kualitas tinggi untuk logika & penulisan', supportsFiles: true },
    ],
  },
  {
    id: 'together',
    name: 'Together AI',
    shortName: 'Together',
    description: 'Cloud cepat untuk model open-source populer (Llama, DeepSeek, Qwen, Mixtral).',
    category: 'paid',
    tierLabel: 'Kredit awal',
    baseUrl: 'https://api.together.xyz/v1',
    placeholder: 'Masukkan API key Together AI...',
    getKeyUrl: 'https://api.together.ai/settings/api-keys',
    getKeyLabel: 'Buka Together AI',
    steps: [
      'Login ke api.together.ai.',
      'Buka Settings → API Keys dan salin kunci Anda.',
      'Tempel di kolom bawah.',
    ],
    models: [
      { id: 'meta-llama/Llama-3.3-70B-Instruct-Turbo', name: 'Llama 3.3 70B Turbo', desc: 'Cepat dan serba bisa', supportsFiles: true },
      { id: 'deepseek-ai/DeepSeek-V3', name: 'DeepSeek V3 (Together)', desc: 'Coding & penalaran kuat', supportsFiles: true },
    ],
  },
  {
    id: 'fireworks',
    name: 'Fireworks AI',
    shortName: 'Fireworks',
    description: 'Infrastruktur open-source berlatensi sangat rendah untuk Llama, DeepSeek, dan Qwen.',
    category: 'paid',
    tierLabel: 'Kredit awal',
    baseUrl: 'https://api.fireworks.ai/inference/v1',
    placeholder: 'fw_...',
    getKeyUrl: 'https://fireworks.ai/account/api-keys',
    getKeyLabel: 'Buka Fireworks AI',
    steps: [
      'Buat akun di fireworks.ai.',
      'Salin kunci dari menu Account → API Keys.',
      'Tempel kunci fw_... di sini.',
    ],
    models: [
      { id: 'accounts/fireworks/models/llama-v3p3-70b-instruct', name: 'Llama 3.3 70B (FW)', desc: 'Respons sangat cepat', supportsFiles: true },
      { id: 'accounts/fireworks/models/deepseek-v3', name: 'DeepSeek V3 (FW)', desc: 'Performa tinggi untuk kode & data', supportsFiles: true },
    ],
  },
  {
    id: 'deepinfra',
    name: 'DeepInfra',
    shortName: 'DeepInfra',
    description: 'Hosting model open-weight ekonomis untuk berbagai ukuran Llama, Qwen, dan Gemma.',
    category: 'paid',
    tierLabel: 'Pay-as-you-go',
    baseUrl: 'https://api.deepinfra.com/v1/openai',
    placeholder: 'Masukkan API key DeepInfra...',
    getKeyUrl: 'https://deepinfra.com/dash/api_keys',
    getKeyLabel: 'Buka DeepInfra',
    steps: [
      'Masuk ke deepinfra.com/dash/api_keys.',
      'Buat token baru lalu tempel di kolom bawah.',
    ],
    models: [
      { id: 'meta-llama/Llama-3.3-70B-Instruct', name: 'Llama 3.3 70B (DI)', desc: 'Stabil dan hemat biaya', supportsFiles: true },
      { id: 'Qwen/Qwen2.5-72B-Instruct', name: 'Qwen 2.5 72B (DI)', desc: 'Kuat untuk multibahasa & analitik', supportsFiles: true },
    ],
  },
  {
    id: 'hyperbolic',
    name: 'Hyperbolic',
    shortName: 'Hyperbolic',
    description: 'Akses mudah ke model open-source besar seperti DeepSeek R1 dan Llama 3.1 405B.',
    category: 'paid',
    tierLabel: 'Kredit awal',
    baseUrl: 'https://api.hyperbolic.xyz/v1',
    placeholder: 'Masukkan API key Hyperbolic...',
    getKeyUrl: 'https://app.hyperbolic.xyz/',
    getKeyLabel: 'Buka Hyperbolic',
    steps: [
      'Login ke app.hyperbolic.xyz.',
      'Buka Settings dan salin API Key Anda.',
      'Tempel di kolom bawah.',
    ],
    models: [
      { id: 'meta-llama/Llama-3.3-70B-Instruct', name: 'Llama 3.3 70B (Hyp)', desc: 'Cepat untuk chat & coding', supportsFiles: true },
      { id: 'deepseek-ai/DeepSeek-R1', name: 'DeepSeek R1 (Hyp)', desc: 'Penalaran mendalam terbuka', supportsFiles: true },
    ],
  },
  {
    id: 'novita',
    name: 'Novita AI',
    shortName: 'Novita',
    description: 'Cloud AI untuk model open-source DeepSeek, Llama, dan Qwen dengan harga terjangkau.',
    category: 'paid',
    tierLabel: 'Kredit awal',
    baseUrl: 'https://api.novita.ai/v3/openai',
    placeholder: 'Masukkan API key Novita AI...',
    getKeyUrl: 'https://novita.ai/settings/key-management',
    getKeyLabel: 'Buka Novita AI',
    steps: [
      'Masuk ke novita.ai → Key Management.',
      'Buat kunci baru dan tempel di bawah.',
    ],
    models: [
      { id: 'meta-llama/llama-3.3-70b-instruct', name: 'Llama 3.3 70B (Novita)', desc: 'Cepat dan konsisten', supportsFiles: true },
      { id: 'deepseek/deepseek-r1', name: 'DeepSeek R1 (Novita)', desc: 'Model reasoning open-source', supportsFiles: true },
    ],
  },
  {
    id: 'nebius',
    name: 'Nebius AI Studio',
    shortName: 'Nebius',
    description: 'Infrastruktur GPU Eropa berkecepatan tinggi untuk berbagai model open-weight terbaru.',
    category: 'paid',
    tierLabel: 'Trial kredit',
    baseUrl: 'https://api.studio.nebius.ai/v1',
    placeholder: 'Masukkan API key Nebius...',
    getKeyUrl: 'https://studio.nebius.ai/',
    getKeyLabel: 'Buka Nebius Studio',
    steps: [
      'Daftar di studio.nebius.ai.',
      'Buka API Keys lalu buat kunci baru.',
      'Tempel di kolom bawah.',
    ],
    models: [
      { id: 'meta-llama/Llama-3.3-70B-Instruct', name: 'Llama 3.3 70B (Nebius)', desc: 'Throughput tinggi untuk chat panjang', supportsFiles: true },
      { id: 'Qwen/Qwen2.5-72B-Instruct', name: 'Qwen 2.5 72B (Nebius)', desc: 'Sangat baik untuk kode & teks', supportsFiles: true },
    ],
  },

  // --- CUSTOM / LOKAL ---
  {
    id: 'custom',
    name: 'Endpoint Kustom',
    shortName: 'Kustom',
    description: 'Hubungkan Ollama lokal, LM Studio, vLLM, atau API kompatibel OpenAI lainnya.',
    category: 'custom',
    tierLabel: 'Lokal / Bebas',
    placeholder: 'API key (kosongkan untuk Ollama lokal)',
    getKeyUrl: 'https://ollama.com/',
    getKeyLabel: 'Unduh Ollama',
    steps: [
      'Pilih preset cepat seperti Ollama Lokal atau LM Studio.',
      'Masukkan URL endpoint kompatibel OpenAI dan ID model.',
      'Isi API key bila server membutuhkannya.',
    ],
    supportsUncensored: true,
    models: [
      { id: 'custom-model', name: 'Model Kustom / Lokal', desc: 'Sesuai ID model (mis. dolphin3, hermes3, llama3.2)', supportsVision: true, supportsFiles: true, isOpenWeightsUncensored: true },
    ],
  },
];

export const CUSTOM_PRESETS = [
  {
    label: 'Dolphin 3 (Ollama Lokal)',
    endpoint: 'http://localhost:11434/v1',
    model: 'dolphin3',
  },
  {
    label: 'Hermes 3 Abliterated',
    endpoint: 'http://localhost:11434/v1',
    model: 'huihui_ai/Hermes-3-Llama-3.2-abliterated',
  },
  {
    label: 'OpenRouter Gratis',
    endpoint: 'https://openrouter.ai/api/v1',
    model: 'openrouter/free',
  },
  {
    label: 'Ollama Standar',
    endpoint: 'http://localhost:11434/v1',
    model: 'llama3.2',
  },
  {
    label: 'LM Studio',
    endpoint: 'http://localhost:1234/v1',
    model: 'local-model',
  },
  {
    label: 'vLLM / LocalAI',
    endpoint: 'http://localhost:8000/v1',
    model: 'default',
  },
];

export const SYSTEM_PRESETS = [
  {
    label: 'Asisten Umum',
    prompt: 'Anda adalah Kumpulan AI, asisten cerdas yang ramah, jelas, dan ringkas dalam Bahasa Indonesia.',
  },
  {
    label: 'Analis File & Data',
    prompt: 'Anda adalah analis dokumen dan data ahli. Ekstrak poin penting, angka utama, risiko, dan kesimpulan terstruktur dari setiap file atau foto yang dikirim pengguna.',
  },
  {
    label: 'Ahli Pemrograman',
    prompt: 'Anda adalah software engineer senior. Berikan kode bersih, aman, siap pakai, serta penjelasan singkat mengenai penyebab bug atau alasan arsitektur.',
  },
  {
    label: 'Editor & Penulis',
    prompt: 'Anda adalah editor profesional. Rapikan tata bahasa, perkuat kejelasan, dan sesuaikan nada tulisan agar alami serta enak dibaca.',
  },
];

export const ACCEPTED_FILE_TYPES =
  'image/*,audio/*,video/*,.pdf,.txt,.md,.markdown,.csv,.tsv,.json,.jsonl,.xml,.yaml,.yml,.html,.htm,.css,.scss,.js,.jsx,.ts,.tsx,.py,.java,.kt,.go,.rs,.rb,.php,.sql,.sh,.c,.h,.cpp,.cs,.swift,.log,.ini,.toml';

export const TEXT_EXT_SET = new Set([
  'txt', 'md', 'markdown', 'csv', 'tsv', 'json', 'jsonl', 'xml', 'yaml', 'yml',
  'html', 'htm', 'css', 'scss', 'js', 'jsx', 'mjs', 'cjs', 'ts', 'tsx',
  'py', 'java', 'kt', 'go', 'rs', 'rb', 'php', 'sql', 'sh', 'bash', 'zsh',
  'c', 'h', 'cpp', 'hpp', 'cs', 'swift', 'r', 'ini', 'toml', 'conf', 'log', 'env', 'svg',
]);

export function formatBytes(bytes: number): string {
  if (!bytes || bytes <= 0) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function getProviderApiKey(provider: ProviderId, apiKeys: ApiKeysState): string {
  if (provider === 'custom') return apiKeys.customKey || '';
  if (provider === 'hf-chat') return apiKeys.huggingface || '';
  if (
    provider === 'gemini' ||
    provider === 'groq' ||
    provider === 'openai' ||
    provider === 'anthropic' ||
    provider === 'deepseek'
  ) {
    return apiKeys[provider] || '';
  }
  return apiKeys.extraKeys?.[provider] || '';
}

export function setProviderApiKey(
  apiKeys: ApiKeysState,
  provider: ProviderId,
  value: string
): ApiKeysState {
  if (provider === 'custom') return { ...apiKeys, customKey: value };
  if (provider === 'hf-chat') return { ...apiKeys, huggingface: value };
  if (
    provider === 'gemini' ||
    provider === 'groq' ||
    provider === 'openai' ||
    provider === 'anthropic' ||
    provider === 'deepseek'
  ) {
    return { ...apiKeys, [provider]: value };
  }
  return {
    ...apiKeys,
    extraKeys: {
      ...(apiKeys.extraKeys || {}),
      [provider]: value,
    },
  };
}

export function getModelDisplayName(
  provider: ProviderId,
  modelId: string,
  customModel?: string
): string {
  if (provider === 'custom') {
    return (customModel || modelId || 'Model Kustom').split('/').pop() || 'Model Kustom';
  }
  const prov = AI_PROVIDERS.find((p) => p.id === provider);
  const found = prov?.models.find((m) => m.id === modelId);
  return found?.name || modelId;
}

export function isProviderReady(
  provider: ProviderId,
  apiKeys: ApiKeysState,
  hasServerGeminiKey: boolean
): boolean {
  if (provider === 'gemini') return hasServerGeminiKey || Boolean(apiKeys.gemini.trim());
  if (provider === 'custom') return Boolean(apiKeys.customEndpoint.trim());
  return Boolean(getProviderApiKey(provider, apiKeys).trim());
}

export function estimateTokens(text: string, attachments: Attachment[] = []): number {
  const charCount = text.length;
  let extra = 0;
  for (const att of attachments) {
    if (att.type === 'image') extra += 260;
    else if (att.textContent) extra += Math.ceil(att.textContent.length / 4);
    else extra += Math.min(2000, Math.ceil((att.size || 0) / 80));
  }
  return Math.max(0, Math.ceil(charCount / 4) + extra);
}

export function buildEffectiveSystemInstruction(
  sessionInstruction: string | undefined,
  profile: UserProfile
): string {
  const parts: string[] = [];
  if (sessionInstruction?.trim()) parts.push(sessionInstruction.trim());
  const profileLines: string[] = [];
  if (profile.name.trim()) profileLines.push(`Nama pengguna: ${profile.name.trim()}.`);
  if (profile.role.trim()) profileLines.push(`Peran/pekerjaan: ${profile.role.trim()}.`);
  if (profile.language.trim()) profileLines.push(`Bahasa utama: ${profile.language.trim()}.`);
  if (profile.tone.trim()) profileLines.push(`Gaya jawaban yang disukai: ${profile.tone.trim()}.`);
  if (profile.extraNotes.trim()) profileLines.push(`Catatan tambahan pengguna: ${profile.extraNotes.trim()}.`);
  if (profileLines.length > 0) {
    parts.push(`Profil & preferensi pengguna:\n${profileLines.join('\n')}`);
  }
  return parts.join('\n\n');
}
