import express from 'express';
import { createServer as createViteServer } from 'vite';
import { GoogleGenAI } from '@google/genai';
import dotenv from 'dotenv';
import path from 'path';
import fs from 'fs';
import http from 'http';

dotenv.config();

// Lazy server-side clients so booting without GEMINI_API_KEY emits no warnings
let _audioAi: GoogleGenAI | null = null;
function getAudioAi(): GoogleGenAI {
  if (!_audioAi) {
    _audioAi = new GoogleGenAI({
      apiKey: process.env.GEMINI_API_KEY,
      apiVersion: 'v1beta',
      httpOptions: {
        headers: {
          'User-Agent': 'aistudio-build',
        },
      },
    });
  }
  return _audioAi;
}

let _defaultGeminiAi: GoogleGenAI | null = null;
function getDefaultGeminiAi(): GoogleGenAI {
  if (!_defaultGeminiAi) {
    _defaultGeminiAi = new GoogleGenAI({
      apiKey: process.env.GEMINI_API_KEY,
      httpOptions: {
        headers: {
          'User-Agent': 'aistudio-build',
        },
      },
    });
  }
  return _defaultGeminiAi;
}

interface IncomingPart {
  type: 'text' | 'image' | 'document' | 'file' | 'audio' | 'video';
  text?: string;
  mime_type?: string;
  data?: string;
  name?: string;
  textContent?: string;
}

interface IncomingMessage {
  role: 'user' | 'assistant' | 'system';
  content: string | IncomingPart[];
}

const TEXT_MIME_PREFIXES = ['text/'];
const TEXT_EXACT_MIMES = new Set([
  'application/json',
  'application/xml',
  'application/javascript',
  'application/typescript',
  'application/x-yaml',
  'application/yaml',
  'application/csv',
  'application/x-sh',
  'application/sql',
  'application/x-httpd-php',
]);

const TEXT_EXTENSIONS = new Set([
  'txt', 'md', 'markdown', 'csv', 'tsv', 'json', 'jsonl', 'xml', 'yaml', 'yml',
  'html', 'htm', 'css', 'scss', 'js', 'jsx', 'mjs', 'cjs', 'ts', 'tsx',
  'py', 'java', 'kt', 'go', 'rs', 'rb', 'php', 'sql', 'sh', 'bash', 'zsh',
  'c', 'h', 'cpp', 'hpp', 'cs', 'swift', 'r', 'ini', 'toml', 'conf', 'log', 'env',
  'svg', 'dockerfile',
]);

function isTextLikeFile(mimeType = '', name = ''): boolean {
  const lowerMime = mimeType.toLowerCase();
  if (TEXT_MIME_PREFIXES.some((p) => lowerMime.startsWith(p))) return true;
  if (TEXT_EXACT_MIMES.has(lowerMime)) return true;
  const ext = name.split('.').pop()?.toLowerCase() || '';
  return TEXT_EXTENSIONS.has(ext);
}

function decodeBase64Text(part: IncomingPart): string {
  if (typeof part.textContent === 'string' && part.textContent.length > 0) {
    return part.textContent;
  }
  if (!part.data) return '';
  try {
    const buf = Buffer.from(part.data, 'base64');
    // Limit to ~180KB of text per file to prevent exceeding model context unexpectedly
    const text = buf.toString('utf-8');
    if (text.length > 180_000) {
      return `${text.slice(0, 180_000)}\n\n[... Isi file dipotong karena sangat panjang ...]`;
    }
    return text;
  } catch {
    return '';
  }
}

function formatTextAttachment(part: IncomingPart): string {
  const label = part.name || 'file';
  const text = decodeBase64Text(part);
  if (text) {
    return `\n\n--- Isi File: ${label} (${part.mime_type || 'text/plain'}) ---\n${text}\n--- Akhir File: ${label} ---\n`;
  }
  return `\n\n[File terlampir: ${label} (${part.mime_type || 'unknown'}) — tidak dapat diekstrak sebagai teks di penyedia ini. Untuk analisis PDF/gambar/audio/video langsung, gunakan model Gemini atau Claude.]`;
}

function toGeminiContentParts(content: string | IncomingPart[]): any[] {
  if (typeof content === 'string') {
    return [{ type: 'text', text: content }];
  }
  if (!Array.isArray(content)) return [{ type: 'text', text: String(content ?? '') }];

  const result: any[] = [];
  for (const part of content) {
    if (part.type === 'text' && part.text) {
      result.push({ type: 'text', text: part.text });
    } else if (part.type === 'image' && part.data) {
      result.push({
        type: 'image',
        mime_type: part.mime_type || 'image/jpeg',
        data: part.data,
      });
    } else if (part.type === 'audio' && part.data) {
      result.push({
        type: 'audio',
        mime_type: part.mime_type || 'audio/mpeg',
        data: part.data,
      });
    } else if (part.type === 'video' && part.data) {
      result.push({
        type: 'video',
        mime_type: part.mime_type || 'video/mp4',
        data: part.data,
      });
    } else if (isTextLikeFile(part.mime_type, part.name)) {
      result.push({ type: 'text', text: formatTextAttachment(part) });
    } else if ((part.type === 'document' || part.type === 'file') && part.data) {
      const mime = part.mime_type || 'application/pdf';
      if (mime === 'application/pdf') {
        result.push({
          type: 'document',
          mime_type: 'application/pdf',
          data: part.data,
        });
      } else {
        result.push({ type: 'text', text: formatTextAttachment(part) });
      }
    }
  }
  return result.length > 0 ? result : [{ type: 'text', text: '' }];
}

function getHeaderString(value: string | string[] | undefined): string {
  if (typeof value === 'string') return value.trim();
  if (Array.isArray(value) && value[0]) return value[0].trim();
  return '';
}

function sanitizeCustomEndpoint(raw: string): string {
  const trimmed = (raw || 'https://api.openai.com/v1').trim().replace(/\/$/, '');
  if (!/^https?:\/\//i.test(trimmed)) {
    return 'https://api.openai.com/v1';
  }
  return trimmed;
}

interface WebSource {
  url: string;
  title?: string;
}

function extractGeminiSources(steps: any[] | undefined): WebSource[] {
  const seen = new Set<string>();
  const sources: WebSource[] = [];
  for (const step of steps ?? []) {
    if (step?.type === 'model_output') {
      for (const block of step.content ?? []) {
        if (block?.type === 'text') {
          for (const ann of block.annotations ?? []) {
            if (ann?.type === 'url_citation' && typeof ann.url === 'string' && !seen.has(ann.url)) {
              seen.add(ann.url);
              sources.push({ url: ann.url, title: ann.title });
            }
          }
        }
      }
    }
  }
  return sources.slice(0, 8);
}

function extractLastUserQuery(messages: IncomingMessage[]): string {
  for (let i = messages.length - 1; i >= 0; i--) {
    if (messages[i].role === 'user') {
      const c = messages[i].content;
      if (typeof c === 'string') return c.trim();
      if (Array.isArray(c)) {
        return c
          .filter((p) => p.type === 'text' && p.text)
          .map((p) => p.text)
          .join(' ')
          .trim();
      }
    }
  }
  return '';
}

function extractReadableError(raw: string, status: number): string {
  try {
    const parsed = JSON.parse(raw);
    const msg =
      parsed?.error?.message ||
      parsed?.error ||
      parsed?.message ||
      raw;
    return typeof msg === 'string' ? msg : JSON.stringify(msg);
  } catch {
    return raw || `HTTP ${status}`;
  }
}

async function startServer() {
  const app = express();
  app.use(express.json({ limit: '50mb' }));

  // Allow cross-origin requests from Capacitor Android APK (https://localhost / capacitor://localhost)
  app.use('/api', (req, res, next) => {
    const origin = getHeaderString(req.headers.origin);
    const allowedOrigins = new Set([
      'https://localhost',
      'http://localhost',
      'capacitor://localhost',
      'ionic://localhost',
      'http://localhost:3000',
    ]);
    const configuredAppUrl = (process.env.APP_URL || '').trim().replace(/\/+$/, '');
    if (configuredAppUrl) allowedOrigins.add(configuredAppUrl);

    if (origin && (allowedOrigins.has(origin) || /^http:\/\/localhost:\d+$/.test(origin))) {
      res.setHeader('Access-Control-Allow-Origin', origin);
      res.setHeader('Vary', 'Origin');
    } else if (!origin) {
      res.setHeader('Access-Control-Allow-Origin', '*');
    }
    res.setHeader('Access-Control-Allow-Methods', 'GET,POST,OPTIONS');
    res.setHeader(
      'Access-Control-Allow-Headers',
      'Content-Type, Authorization, x-gemini-key, x-openai-key, x-anthropic-key, x-groq-key, x-deepseek-key, x-custom-key, x-custom-endpoint, x-provider-key, x-hf-token'
    );
    if (req.method === 'OPTIONS') {
      res.status(204).end();
      return;
    }
    next();
  });

  // Check whether server-side Gemini key exists (boolean only, never exposes secret)
  app.get('/api/status', (_req, res) => {
    res.json({
      hasServerGeminiKey: Boolean(process.env.GEMINI_API_KEY && process.env.GEMINI_API_KEY.trim().length > 0),
    });
  });

  // Real API key verification endpoint
  app.post('/api/test-key', async (req, res) => {
    try {
      const { provider, apiKey, customEndpoint, model } = req.body as {
        provider: string;
        apiKey?: string;
        customEndpoint?: string;
        model?: string;
      };

      const trimmedKey = (apiKey || '').trim();

      if (provider === 'gemini') {
        const effectiveKey = trimmedKey || (process.env.GEMINI_API_KEY || '').trim();
        if (!effectiveKey) {
          return res.status(400).json({ ok: false, message: 'Kunci API Gemini belum tersedia.' });
        }
        const ai = new GoogleGenAI({
          apiKey: effectiveKey,
          httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
        });
        const testModel = model || 'gemini-3.5-flash-lite';
        const interaction = await ai.interactions.create({
          model: testModel,
          input: 'Balas dengan satu kata: OK',
          store: false,
        });
        if (!interaction.output_text && interaction.output_text !== '') {
          return res.status(502).json({ ok: false, message: 'Respons Gemini tidak valid.' });
        }
        return res.json({
          ok: true,
          message: trimmedKey
            ? 'Kunci Gemini pribadi aktif dan terverifikasi.'
            : 'Kunci Gemini bawaan aktif dan siap dipakai.',
        });
      }

      if (provider === 'huggingface') {
        if (!trimmedKey) {
          return res.status(400).json({ ok: false, message: 'Masukkan token Hugging Face (hf_...) terlebih dahulu.' });
        }
        const r = await fetch('https://huggingface.co/api/whoami-v2', {
          method: 'GET',
          headers: {
            Authorization: `Bearer ${trimmedKey}`,
          },
        });
        if (!r.ok) {
          const text = await r.text();
          return res.status(r.status).json({ ok: false, message: extractReadableError(text, r.status) });
        }
        const data: any = await r.json().catch(() => ({}));
        const username = data?.name ? ` (@${data.name})` : '';
        return res.json({
          ok: true,
          message: `Token Hugging Face valid${username}. Siap untuk Kokoro-82M, Wan, LTX-Video & CogVideoX.`,
        });
      }

      if (provider === 'anthropic') {
        if (!trimmedKey) {
          return res.status(400).json({ ok: false, message: 'Masukkan kunci API Anthropic terlebih dahulu.' });
        }
        const r = await fetch('https://api.anthropic.com/v1/messages', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'x-api-key': trimmedKey,
            'anthropic-version': '2023-06-01',
          },
          body: JSON.stringify({
            model: model || 'claude-3-5-haiku-20241022',
            max_tokens: 5,
            messages: [{ role: 'user', content: 'Hi' }],
          }),
        });
        if (!r.ok) {
          const text = await r.text();
          return res.status(r.status).json({ ok: false, message: extractReadableError(text, r.status) });
        }
        return res.json({ ok: true, message: 'Kunci Anthropic Claude valid dan siap digunakan.' });
      }

      const OPENAI_COMPAT_BASE_URLS: Record<string, string> = {
        openai: 'https://api.openai.com/v1',
        groq: 'https://api.groq.com/openai/v1',
        deepseek: 'https://api.deepseek.com',
        openrouter: 'https://openrouter.ai/api/v1',
        nvidia: 'https://integrate.api.nvidia.com/v1',
        cerebras: 'https://api.cerebras.ai/v1',
        sambanova: 'https://api.sambanova.ai/v1',
        github: 'https://models.inference.ai.azure.com',
        'hf-chat': 'https://router.huggingface.co/v1',
        xai: 'https://api.x.ai/v1',
        perplexity: 'https://api.perplexity.ai',
        mistral: 'https://api.mistral.ai/v1',
        cohere: 'https://api.cohere.ai/compatibility/v1',
        qwen: 'https://dashscope-intl.aliyuncs.com/compatible-mode/v1',
        moonshot: 'https://api.moonshot.ai/v1',
        zhipu: 'https://open.bigmodel.cn/api/paas/v4',
        together: 'https://api.together.xyz/v1',
        fireworks: 'https://api.fireworks.ai/inference/v1',
        siliconflow: 'https://api.siliconflow.com/v1',
        deepinfra: 'https://api.deepinfra.com/v1/openai',
        hyperbolic: 'https://api.hyperbolic.xyz/v1',
        novita: 'https://api.novita.ai/v3/openai',
        nebius: 'https://api.studio.nebius.ai/v1',
        venice: 'https://api.venice.ai/api/v1',
      };

      if (provider in OPENAI_COMPAT_BASE_URLS || provider === 'custom') {
        const baseUrl =
          provider === 'custom'
            ? sanitizeCustomEndpoint(customEndpoint || '')
            : OPENAI_COMPAT_BASE_URLS[provider];

        if (!trimmedKey && provider !== 'custom') {
          return res.status(400).json({ ok: false, message: `Masukkan kunci API ${provider.toUpperCase()} terlebih dahulu.` });
        }

        try {
          new URL(baseUrl);
        } catch {
          return res.status(400).json({ ok: false, message: 'URL endpoint kustom tidak valid.' });
        }

        const headers: Record<string, string> = {};
        if (trimmedKey) headers['Authorization'] = `Bearer ${trimmedKey}`;

        // Perplexity does not expose GET /models on all plans; validate with a minimal POST if GET fails with 404/405
        const r = await fetch(`${baseUrl}/models`, {
          method: 'GET',
          headers,
        });

        if (r.status === 404 || r.status === 405) {
          const chatTest = await fetch(`${baseUrl}/chat/completions`, {
            method: 'POST',
            headers: { ...headers, 'Content-Type': 'application/json' },
            body: JSON.stringify({
              model: model || 'sonar',
              max_tokens: 4,
              messages: [{ role: 'user', content: 'Hi' }],
            }),
          });
          if (!chatTest.ok) {
            const text = await chatTest.text();
            return res.status(chatTest.status).json({ ok: false, message: extractReadableError(text, chatTest.status) });
          }
          return res.json({ ok: true, message: 'Terhubung dan siap digunakan.' });
        }

        if (!r.ok) {
          const text = await r.text();
          return res.status(r.status).json({ ok: false, message: extractReadableError(text, r.status) });
        }

        const data: any = await r.json().catch(() => ({}));
        const count = Array.isArray(data?.data) ? data.data.length : 0;
        return res.json({
          ok: true,
          message:
            count > 0
              ? `Terhubung! ${count} model terdeteksi.`
              : 'Terhubung dan siap digunakan.',
        });
      }

      return res.status(400).json({ ok: false, message: 'Penyedia AI tidak dikenali.' });
    } catch (err: any) {
      return res.status(500).json({
        ok: false,
        message: err?.message || 'Gagal menguji koneksi ke penyedia AI.',
      });
    }
  });

  // Multi-provider streaming chat endpoint (with optional real-time Web Search grounding)
  app.post('/api/chat', async (req, res) => {
    try {
      const {
        provider,
        model,
        messages,
        systemInstruction,
        stream = true,
        useWebSearch = false,
      } = req.body as {
        provider: string;
        model?: string;
        messages: IncomingMessage[];
        systemInstruction?: string;
        stream?: boolean;
        useWebSearch?: boolean;
      };

      const geminiKey = getHeaderString(req.headers['x-gemini-key']) || (process.env.GEMINI_API_KEY || '').trim();
      const openaiKey = getHeaderString(req.headers['x-openai-key']);
      const anthropicKey = getHeaderString(req.headers['x-anthropic-key']);
      const groqKey = getHeaderString(req.headers['x-groq-key']);
      const deepseekKey = getHeaderString(req.headers['x-deepseek-key']);
      const customKey = getHeaderString(req.headers['x-custom-key']);
      const customEndpoint = sanitizeCustomEndpoint(getHeaderString(req.headers['x-custom-endpoint']));

      const safeMessages = Array.isArray(messages) ? messages : [];
      if (safeMessages.length === 0) {
        return res.status(400).json({ error: 'Pesan tidak boleh kosong.' });
      }

      if (provider === 'gemini') {
        if (!geminiKey) {
          return res.status(400).json({
            error: 'Kunci API Gemini belum dikonfigurasi. Tambahkan kunci di Pusat Kunci API.',
          });
        }

        const ai = new GoogleGenAI({
          apiKey: geminiKey,
          httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
        });

        let geminiInput: any;
        if (safeMessages.length === 1) {
          const single = safeMessages[0];
          const parts = toGeminiContentParts(single.content);
          geminiInput =
            parts.length === 1 && parts[0].type === 'text' ? parts[0].text : parts;
        } else {
          geminiInput = safeMessages.map((m) => {
            if (m.role === 'assistant') {
              const text =
                typeof m.content === 'string'
                  ? m.content
                  : m.content.map((p) => p.text || '').join('\n');
              return { type: 'model_output', content: [{ type: 'text', text }] };
            }
            return { type: 'user_input', content: toGeminiContentParts(m.content) };
          });
        }

        const resolvedModel = (model || 'gemini-helium').trim();
        const tools = useWebSearch ? [{ type: 'google_search' as const }] : undefined;

        if (stream) {
          res.setHeader('Content-Type', 'text/event-stream');
          res.setHeader('Cache-Control', 'no-cache');
          res.setHeader('Connection', 'keep-alive');

          try {
            const geminiStream = await ai.interactions.create({
              model: resolvedModel,
              input: geminiInput,
              system_instruction: systemInstruction || undefined,
              tools,
              stream: true,
              store: false,
            });

            const emittedSources: WebSource[] = [];
            const seenUrls = new Set<string>();

            for await (const event of geminiStream as any) {
              if (event.event_type === 'step.delta' && event.delta?.type === 'text' && event.delta.text) {
                res.write(`data: ${JSON.stringify({ text: event.delta.text })}\n\n`);
              } else if (event.event_type === 'step.stop' && event.step) {
                const found = extractGeminiSources([event.step]);
                for (const s of found) {
                  if (!seenUrls.has(s.url)) {
                    seenUrls.add(s.url);
                    emittedSources.push(s);
                  }
                }
              } else if (event.event_type === 'interaction.completed' && event.interaction?.steps) {
                const found = extractGeminiSources(event.interaction.steps);
                for (const s of found) {
                  if (!seenUrls.has(s.url)) {
                    seenUrls.add(s.url);
                    emittedSources.push(s);
                  }
                }
              }
            }
            if (emittedSources.length > 0) {
              res.write(`data: ${JSON.stringify({ sources: emittedSources })}\n\n`);
            }
            res.write('data: [DONE]\n\n');
            res.end();
          } catch (streamErr: any) {
            console.error('Gemini Stream Error:', streamErr);
            res.write(
              `data: ${JSON.stringify({ error: streamErr?.message || 'Terjadi kesalahan saat streaming dari Gemini.' })}\n\n`
            );
            res.end();
          }
        } else {
          const interaction = await ai.interactions.create({
            model: resolvedModel,
            input: geminiInput,
            system_instruction: systemInstruction || undefined,
            tools,
            store: false,
          });
          const sources = useWebSearch ? extractGeminiSources(interaction.steps as any) : [];
          return res.json({ text: interaction.output_text || '', sources });
        }
        return;
      }

      // Optional Web Search grounding assist for non-Gemini providers using server Gemini key
      let effectiveSystemInstruction = systemInstruction || '';
      let assistedSources: WebSource[] = [];
      if (useWebSearch && geminiKey && provider !== 'perplexity') {
        const lastQuery = extractLastUserQuery(safeMessages);
        if (lastQuery) {
          try {
            const searchAi = new GoogleGenAI({
              apiKey: geminiKey,
              httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
            });
            const searchRes = await searchAi.interactions.create({
              model: 'gemini-3.5-flash-lite',
              input: `Cari informasi terbaru dan ringkas fakta penting beserta tanggal relevan untuk pertanyaan ini:\n${lastQuery}`,
              tools: [{ type: 'google_search' }],
              store: false,
            });
            assistedSources = extractGeminiSources(searchRes.steps as any);
            const webSummary = (searchRes.output_text || '').trim();
            if (webSummary) {
              effectiveSystemInstruction = [
                effectiveSystemInstruction,
                `Konteks hasil pencarian web terbaru (gunakan sebagai referensi akurat saat menjawab):\n${webSummary}`,
              ]
                .filter(Boolean)
                .join('\n\n');
            }
          } catch (searchErr) {
            console.error('Web Search Assist Error:', searchErr);
          }
        }
      }

      const OPENAI_COMPAT_CHAT_URLS: Record<string, string> = {
        openai: 'https://api.openai.com/v1',
        groq: 'https://api.groq.com/openai/v1',
        deepseek: 'https://api.deepseek.com',
        openrouter: 'https://openrouter.ai/api/v1',
        nvidia: 'https://integrate.api.nvidia.com/v1',
        cerebras: 'https://api.cerebras.ai/v1',
        sambanova: 'https://api.sambanova.ai/v1',
        github: 'https://models.inference.ai.azure.com',
        'hf-chat': 'https://router.huggingface.co/v1',
        xai: 'https://api.x.ai/v1',
        perplexity: 'https://api.perplexity.ai',
        mistral: 'https://api.mistral.ai/v1',
        cohere: 'https://api.cohere.ai/compatibility/v1',
        qwen: 'https://dashscope-intl.aliyuncs.com/compatible-mode/v1',
        moonshot: 'https://api.moonshot.ai/v1',
        zhipu: 'https://open.bigmodel.cn/api/paas/v4',
        together: 'https://api.together.xyz/v1',
        fireworks: 'https://api.fireworks.ai/inference/v1',
        siliconflow: 'https://api.siliconflow.com/v1',
        deepinfra: 'https://api.deepinfra.com/v1/openai',
        hyperbolic: 'https://api.hyperbolic.xyz/v1',
        novita: 'https://api.novita.ai/v3/openai',
        nebius: 'https://api.studio.nebius.ai/v1',
        venice: 'https://api.venice.ai/api/v1',
      };

      if (provider in OPENAI_COMPAT_CHAT_URLS || provider === 'custom') {
        const genericKey = getHeaderString(req.headers['x-provider-key']);
        const hfTokenHeader = getHeaderString(req.headers['x-hf-token']);

        let apiKey = genericKey || openaiKey;
        let endpoint = 'https://api.openai.com/v1/chat/completions';

        if (provider === 'groq') {
          apiKey = groqKey || genericKey;
          endpoint = `${OPENAI_COMPAT_CHAT_URLS.groq}/chat/completions`;
        } else if (provider === 'deepseek') {
          apiKey = deepseekKey || genericKey;
          endpoint = `${OPENAI_COMPAT_CHAT_URLS.deepseek}/chat/completions`;
        } else if (provider === 'hf-chat') {
          apiKey = hfTokenHeader || genericKey;
          endpoint = `${OPENAI_COMPAT_CHAT_URLS['hf-chat']}/chat/completions`;
        } else if (provider === 'custom') {
          apiKey = customKey || genericKey;
          endpoint = `${customEndpoint}/chat/completions`;
        } else {
          apiKey = genericKey;
          endpoint = `${OPENAI_COMPAT_CHAT_URLS[provider]}/chat/completions`;
        }

        if (!apiKey && provider !== 'custom') {
          return res.status(400).json({
            error: `Kunci API ${provider.toUpperCase()} belum diisi. Buka Pusat Kunci API untuk menambahkannya.`,
          });
        }

        const formattedMsgs: any[] = [];
        if (effectiveSystemInstruction) {
          formattedMsgs.push({ role: 'system', content: effectiveSystemInstruction });
        }

        for (const m of safeMessages) {
          if (typeof m.content === 'string') {
            formattedMsgs.push({ role: m.role, content: m.content });
          } else if (Array.isArray(m.content)) {
            const contentParts: any[] = [];
            for (const part of m.content) {
              if (part.type === 'text' && part.text) {
                contentParts.push({ type: 'text', text: part.text });
              } else if (part.type === 'image' && part.data) {
                // Only send native image_url for vision-capable providers (openai, custom, groq vision)
                if (provider === 'deepseek') {
                  contentParts.push({
                    type: 'text',
                    text: `[Gambar terlampir: ${part.name || 'gambar'} — model DeepSeek ini berbasis teks. Gunakan Gemini, GPT-4o, atau Claude untuk analisis gambar.]`,
                  });
                } else {
                  contentParts.push({
                    type: 'image_url',
                    image_url: {
                      url: `data:${part.mime_type || 'image/jpeg'};base64,${part.data}`,
                    },
                  });
                }
              } else {
                contentParts.push({
                  type: 'text',
                  text: formatTextAttachment(part),
                });
              }
            }
            // Collapse single text part for maximum compatibility with text-only endpoints (e.g. DeepSeek, Groq)
            if (contentParts.every((p) => p.type === 'text')) {
              formattedMsgs.push({
                role: m.role,
                content: contentParts.map((p) => p.text).join('\n'),
              });
            } else {
              formattedMsgs.push({ role: m.role, content: contentParts });
            }
          }
        }

        const headers: Record<string, string> = {
          'Content-Type': 'application/json',
        };
        if (apiKey) {
          headers['Authorization'] = `Bearer ${apiKey}`;
        }

        const response = await fetch(endpoint, {
          method: 'POST',
          headers,
          body: JSON.stringify({
            model: (model || 'gpt-4o-mini').trim(),
            messages: formattedMsgs,
            stream,
          }),
        });

        if (!response.ok) {
          const errText = await response.text();
          return res.status(response.status).json({
            error: extractReadableError(errText, response.status),
          });
        }

        if (stream) {
          res.setHeader('Content-Type', 'text/event-stream');
          res.setHeader('Cache-Control', 'no-cache');
          res.setHeader('Connection', 'keep-alive');

          const reader = response.body?.getReader();
          if (!reader) {
            res.write(`data: ${JSON.stringify({ error: 'Stream respons tidak tersedia.' })}\n\n`);
            res.end();
            return;
          }

          const decoder = new TextDecoder();
          let buffer = '';

          while (true) {
            const { done, value } = await reader.read();
            if (done) break;
            buffer += decoder.decode(value, { stream: true });
            const lines = buffer.split('\n');
            buffer = lines.pop() || '';

            for (const line of lines) {
              const trimmed = line.trim();
              if (!trimmed.startsWith('data:')) continue;
              const dataStr = trimmed.slice(5).trim();
              if (!dataStr || dataStr === '[DONE]') {
                continue;
              }
              try {
                const json = JSON.parse(dataStr);
                const content = json.choices?.[0]?.delta?.content || '';
                if (content) {
                  res.write(`data: ${JSON.stringify({ text: content })}\n\n`);
                }
              } catch {
                // Ignore incomplete SSE chunks
              }
            }
          }
          if (assistedSources.length > 0) {
            res.write(`data: ${JSON.stringify({ sources: assistedSources })}\n\n`);
          }
          res.write('data: [DONE]\n\n');
          res.end();
        } else {
          const data: any = await response.json();
          const text = data.choices?.[0]?.message?.content || '';
          return res.json({ text, sources: assistedSources });
        }
        return;
      }

      if (provider === 'anthropic') {
        if (!anthropicKey) {
          return res.status(400).json({
            error: 'Kunci API Anthropic belum diisi. Buka Pusat Kunci API untuk menambahkannya.',
          });
        }

        const anthropicMsgs = safeMessages.map((m) => {
          const role = m.role === 'assistant' ? 'assistant' : 'user';
          if (typeof m.content === 'string') {
            return { role, content: m.content };
          }
          const contentParts: any[] = [];
          for (const part of m.content) {
            if (part.type === 'text' && part.text) {
              contentParts.push({ type: 'text', text: part.text });
            } else if (part.type === 'image' && part.data) {
              contentParts.push({
                type: 'image',
                source: {
                  type: 'base64',
                  media_type: part.mime_type || 'image/jpeg',
                  data: part.data,
                },
              });
            } else if ((part.type === 'document' || part.type === 'file') && part.mime_type === 'application/pdf' && part.data) {
              contentParts.push({
                type: 'document',
                source: {
                  type: 'base64',
                  media_type: 'application/pdf',
                  data: part.data,
                },
              });
            } else {
              contentParts.push({
                type: 'text',
                text: formatTextAttachment(part),
              });
            }
          }
          return { role, content: contentParts };
        });

        const response = await fetch('https://api.anthropic.com/v1/messages', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'x-api-key': anthropicKey,
            'anthropic-version': '2023-06-01',
          },
          body: JSON.stringify({
            model: (model || 'claude-3-5-sonnet-20241022').trim(),
            max_tokens: 4096,
            system: effectiveSystemInstruction || undefined,
            messages: anthropicMsgs,
            stream,
          }),
        });

        if (!response.ok) {
          const errText = await response.text();
          return res.status(response.status).json({
            error: extractReadableError(errText, response.status),
          });
        }

        if (stream) {
          res.setHeader('Content-Type', 'text/event-stream');
          res.setHeader('Cache-Control', 'no-cache');
          res.setHeader('Connection', 'keep-alive');

          const reader = response.body?.getReader();
          if (!reader) {
            res.write(`data: ${JSON.stringify({ error: 'Stream respons tidak tersedia.' })}\n\n`);
            res.end();
            return;
          }

          const decoder = new TextDecoder();
          let buffer = '';

          while (true) {
            const { done, value } = await reader.read();
            if (done) break;
            buffer += decoder.decode(value, { stream: true });
            const lines = buffer.split('\n');
            buffer = lines.pop() || '';

            for (const line of lines) {
              const trimmed = line.trim();
              if (!trimmed.startsWith('data:')) continue;
              const dataStr = trimmed.slice(5).trim();
              if (!dataStr) continue;
              try {
                const json = JSON.parse(dataStr);
                if (json.type === 'content_block_delta' && json.delta?.text) {
                  res.write(`data: ${JSON.stringify({ text: json.delta.text })}\n\n`);
                }
              } catch {
                // Ignore incomplete SSE chunks
              }
            }
          }
          if (assistedSources.length > 0) {
            res.write(`data: ${JSON.stringify({ sources: assistedSources })}\n\n`);
          }
          res.write('data: [DONE]\n\n');
          res.end();
        } else {
          const data: any = await response.json();
          const text = data.content?.[0]?.text || '';
          return res.json({ text, sources: assistedSources });
        }
        return;
      }

      return res.status(400).json({ error: 'Penyedia AI tidak valid.' });
    } catch (err: any) {
      console.error('Chat API Error:', err);
      if (!res.headersSent) {
        res.status(500).json({ error: err?.message || 'Terjadi kesalahan pada server.' });
      }
    }
  });

  // Text-to-Speech endpoint (Gemini 3.8 TTS built-in + Open-Source Kokoro-82M via Hugging Face)
  app.post('/api/tts', async (req, res) => {
    try {
      const {
        engine = 'gemini-lite', // 'gemini-lite' | 'gemini-dialogue' | 'kokoro'
        text = '',
        voice = 'Kore',
        language = 'id-ID',
        style = 'Natural, jelas, dan bersahabat',
        dialogueLines, // [{ speaker, voice, style, text }]
      } = req.body as {
        engine?: 'gemini-lite' | 'gemini-dialogue' | 'kokoro';
        text?: string;
        voice?: string;
        language?: string;
        style?: string;
        dialogueLines?: { speaker: string; voice: string; style?: string; text: string }[];
      };

      const userGeminiKey = getHeaderString(req.headers['x-gemini-key']);
      const hfToken = getHeaderString(req.headers['x-hf-token']);

      if (engine === 'kokoro') {
        const cleanText = text.trim();
        if (!cleanText) {
          return res.status(400).json({ error: 'Masukkan teks yang ingin diubah menjadi suara.' });
        }
        if (!hfToken) {
          return res.status(400).json({
            error: 'Token Hugging Face belum diisi. Tambahkan token gratis (hf_...) di Pusat Kunci API untuk memakai Kokoro-82M open-source.',
          });
        }

        const hfRes = await fetch('https://router.huggingface.co/hf-inference/models/hexgrad/Kokoro-82M', {
          method: 'POST',
          headers: {
            Authorization: `Bearer ${hfToken}`,
            'Content-Type': 'application/json',
          },
          body: JSON.stringify({
            inputs: cleanText,
          }),
        });

        if (!hfRes.ok) {
          const errText = await hfRes.text();
          if (hfRes.status === 503) {
            return res.status(503).json({
              error: 'Model Kokoro-82M sedang memuat di server Hugging Face. Tunggu beberapa detik lalu coba lagi.',
            });
          }
          return res.status(hfRes.status).json({
            error: extractReadableError(errText, hfRes.status),
          });
        }

        const mimeType = hfRes.headers.get('content-type') || 'audio/flac';
        const arrayBuf = await hfRes.arrayBuffer();
        const audioBase64 = Buffer.from(arrayBuf).toString('base64');
        return res.json({
          audioBase64,
          mimeType,
          engine: 'kokoro',
        });
      }

      // Gemini TTS requires either user key or server GEMINI_API_KEY
      const hasEffectiveKey = Boolean(userGeminiKey || (process.env.GEMINI_API_KEY || '').trim());
      if (!hasEffectiveKey) {
        return res.status(400).json({ error: 'Kunci API Gemini belum tersedia di server.' });
      }

      const client = userGeminiKey
        ? new GoogleGenAI({
            apiKey: userGeminiKey,
            apiVersion: 'v1beta',
            httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
          })
        : getAudioAi();

      if (engine === 'gemini-dialogue') {
        const lines = Array.isArray(dialogueLines)
          ? dialogueLines.filter((l) => l && l.text && l.text.trim())
          : [];
        if (lines.length < 2) {
          return res.status(400).json({ error: 'Masukkan minimal 2 baris dialog untuk mode 2 pembicara.' });
        }

        const uniqueSpeakers = new Map<string, string>();
        lines.forEach((l) => {
          const sp = l.speaker.trim() || 'Pembicara';
          if (!uniqueSpeakers.has(sp)) uniqueSpeakers.set(sp, l.voice || 'Kore');
        });

        const interaction = await client.interactions.create({
          model: 'gemini-3.8-flash-tts',
          input: lines.map((l) => ({
            type: 'text',
            text: `${l.speaker.trim() || 'Pembicara'}: ${l.text.trim()}`,
            annotations: [
              {
                type: 'speech_metadata',
                speaker: l.speaker.trim() || 'Pembicara',
                style: l.style?.trim() || 'Natural, ekspresif, dialog podcast santai',
              },
            ],
          })),
          response_format: { type: 'audio' },
          generation_config: {
            speech_config: {
              speakers: Array.from(uniqueSpeakers.entries()).map(([speaker, spVoice]) => ({
                speaker,
                voice: spVoice,
              })),
            },
          },
          store: false,
        });

        const audio = interaction.output_audio;
        if (!audio?.data) {
          return res.status(502).json({ error: 'Gemini TTS tidak mengembalikan data audio.' });
        }
        return res.json({
          audioBase64: audio.data,
          mimeType: audio.mime_type || 'audio/wav',
          engine: 'gemini-dialogue',
        });
      }

      // Default: Single speaker Gemini 3.8 Flash Lite TTS
      const cleanText = text.trim();
      if (!cleanText) {
        return res.status(400).json({ error: 'Masukkan teks yang ingin diubah menjadi suara.' });
      }

      const interaction = await client.interactions.create({
        model: 'gemini-3.8-flash-lite-tts',
        input: [
          {
            type: 'text',
            text: cleanText,
            annotations: [
              {
                type: 'speech_metadata',
                style: style.trim() || 'Natural, jelas, dan bersahabat',
              },
            ],
          },
        ],
        response_format: { type: 'audio' },
        generation_config: {
          speech_config: [
            {
              language: language || 'id-ID',
              voice: voice || 'Kore',
            },
          ],
        },
        store: false,
      });

      const audio = interaction.output_audio;
      if (!audio?.data) {
        return res.status(502).json({ error: 'Gemini TTS tidak mengembalikan data audio.' });
      }
      return res.json({
        audioBase64: audio.data,
        mimeType: audio.mime_type || 'audio/wav',
        engine: 'gemini-lite',
      });
    } catch (err: any) {
      console.error('TTS API Error:', err);
      return res.status(500).json({
        error: err?.message || 'Gagal menghasilkan suara.',
      });
    }
  });

  // Procedural HTML5 Canvas 2D Text-to-Animation endpoint (free, fast, runs at 60fps in browser!)
  app.post('/api/generate-animation', async (req, res) => {
    try {
      const {
        prompt,
        style = 'Futuristik Sinematik',
        duration = 6,
      } = req.body as {
        prompt?: string;
        style?: string;
        duration?: number;
      };

      const cleanPrompt = (prompt || '').trim();
      if (!cleanPrompt) {
        return res.status(400).json({ error: 'Deskripsikan animasi yang ingin dibuat terlebih dahulu.' });
      }

      const userGeminiKey = getHeaderString(req.headers['x-gemini-key']);
      const hasEffectiveKey = Boolean(userGeminiKey || (process.env.GEMINI_API_KEY || '').trim());
      if (!hasEffectiveKey) {
        return res.status(400).json({ error: 'Kunci API Gemini belum tersedia di server.' });
      }

      const client = userGeminiKey
        ? new GoogleGenAI({
            apiKey: userGeminiKey,
            httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
          })
        : getDefaultGeminiAi();

      const systemPrompt = [
        'Anda adalah motion designer dan creative coder ahli HTML5 Canvas 2D.',
        'Tugas Anda: membuat fungsi animasi Canvas 2D murni (tanpa library eksternal, tanpa fetch, tanpa DOM, tanpa HTML) yang indah, halus, hidup, dan loop mulus.',
        'Kembalikan JSON sesuai skema: { title, summary, narrationScript, code }.',
        'Aturan untuk field "code":',
        '- Berisi HANYA isi tubuh fungsi drawFrame(ctx, w, h, t, duration) (tanpa pembungkus "function drawFrame(...) {").',
        '- Parameter yang tersedia: ctx (CanvasRenderingContext2D), w (number lebar canvas), h (number tinggi canvas), t (number waktu detik dari 0 sampai duration, looping), duration (number total detik).',
        '- Buat visual yang kaya: gradasi latar belakang atmosferik, pencahayaan/glow halus, banyak elemen bergerak (partikel, bentuk geometris, gelombang, karakter sederhana, atau objek utama sesuai prompt), perspektif kedalaman, dan komposisi proporsional terhadap w dan h.',
        '- Hindari Math.random() yang berubah tiap frame agar tidak berkedip; gunakan seed deterministik (misalnya Math.sin(i * 12.9898) * 43758.5453) untuk posisi bintang/partikel.',
        '- Jangan pernah mengakses window, document, fetch, eval, atau localStorage di dalam code.',
        '- Pastikan tidak ada syntax error JavaScript.',
        '- Field "title" singkat (maks 5 kata) dalam Bahasa Indonesia.',
        '- Field "summary" 1 kalimat penjelasan visual animasi dalam Bahasa Indonesia.',
        '- Field "narrationScript" 1-2 kalimat narasi Bahasa Indonesia yang cocok dibacakan sebagai suara latar animasi.',
      ].join('\n');

      const interaction = await client.interactions.create({
        model: 'gemini-helium',
        input: `Buat animasi HTML5 Canvas 2D berdurasi ${duration} detik dengan gaya "${style}" untuk deskripsi berikut:\n\n${cleanPrompt}`,
        system_instruction: systemPrompt,
        response_format: {
          type: 'text',
          mime_type: 'application/json',
          schema: {
            type: 'object',
            properties: {
              title: { type: 'string', description: 'Judul singkat animasi dalam Bahasa Indonesia' },
              summary: { type: 'string', description: 'Penjelasan singkat visual animasi' },
              narrationScript: { type: 'string', description: 'Naskah voiceover singkat Bahasa Indonesia' },
              code: { type: 'string', description: 'Isi tubuh fungsi JavaScript Canvas 2D drawFrame(ctx, w, h, t, duration)' },
            },
            required: ['title', 'summary', 'narrationScript', 'code'],
          },
        },
        store: false,
      });

      const rawJson = interaction.output_text?.trim() || '{}';
      const parsed = JSON.parse(rawJson);

      if (!parsed?.code || typeof parsed.code !== 'string') {
        return res.status(502).json({ error: 'Model tidak menghasilkan kode animasi yang valid.' });
      }

      return res.json({
        title: parsed.title || 'Animasi Kustom',
        summary: parsed.summary || '',
        narrationScript: parsed.narrationScript || '',
        code: parsed.code,
      });
    } catch (err: any) {
      console.error('Animation API Error:', err);
      return res.status(500).json({
        error: err?.message || 'Gagal membuat animasi.',
      });
    }
  });

  // Open-Source Text-to-Video endpoint via Hugging Face Inference Router
  app.post('/api/generate-video', async (req, res) => {
    try {
      const {
        model = 'Wan-AI/Wan2.2-TI2V-5B',
        prompt,
      } = req.body as {
        model?: string;
        prompt?: string;
      };

      const cleanPrompt = (prompt || '').trim();
      if (!cleanPrompt) {
        return res.status(400).json({ error: 'Masukkan deskripsi video/animasi terlebih dahulu.' });
      }

      const hfToken = getHeaderString(req.headers['x-hf-token']);
      if (!hfToken) {
        return res.status(400).json({
          error: 'Token Hugging Face belum diisi. Buka Pusat Kunci API lalu masukkan token gratis (hf_...) untuk menjalankan model video open-source seperti Wan, LTX-Video, atau CogVideoX.',
        });
      }

      const allowedModels = new Set([
        'Wan-AI/Wan2.2-TI2V-5B',
        'Lightricks/LTX-Video',
        'THUDM/CogVideoX-5b',
        'tencent/HunyuanVideo',
      ]);
      const targetModel = allowedModels.has(model) ? model : 'Wan-AI/Wan2.2-TI2V-5B';

      const hfRes = await fetch(`https://router.huggingface.co/hf-inference/models/${targetModel}`, {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${hfToken}`,
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({
          inputs: cleanPrompt,
        }),
      });

      if (!hfRes.ok) {
        const errText = await hfRes.text();
        if (hfRes.status === 503) {
          return res.status(503).json({
            error: `Model ${targetModel} sedang dimuat atau antre di Hugging Face. Coba ulangi sebentar lagi atau gunakan mode Animasi AI Instan.`,
          });
        }
        return res.status(hfRes.status).json({
          error: extractReadableError(errText, hfRes.status),
        });
      }

      const contentType = hfRes.headers.get('content-type') || 'video/mp4';
      const arrayBuf = await hfRes.arrayBuffer();
      const videoBase64 = Buffer.from(arrayBuf).toString('base64');

      return res.json({
        videoBase64,
        mimeType: contentType.startsWith('video/') ? contentType : 'video/mp4',
        model: targetModel,
      });
    } catch (err: any) {
      console.error('Video API Error:', err);
      return res.status(500).json({
        error: err?.message || 'Gagal menghubungi endpoint video open-source.',
      });
    }
  });

  // Open-Source Text-to-Image endpoint via Hugging Face Inference Router
  app.post('/api/generate-image', async (req, res) => {
    try {
      const {
        model = 'black-forest-labs/FLUX.1-schnell',
        prompt,
        width = 1024,
        height = 1024,
      } = req.body as {
        model?: string;
        prompt?: string;
        width?: number;
        height?: number;
      };

      const cleanPrompt = (prompt || '').trim();
      if (!cleanPrompt) {
        return res.status(400).json({ error: 'Masukkan deskripsi gambar terlebih dahulu.' });
      }

      const hfToken = getHeaderString(req.headers['x-hf-token']);
      if (!hfToken) {
        return res.status(400).json({
          error: 'Token Hugging Face belum diisi. Buka Pusat Kunci API dan masukkan token gratis (hf_...) untuk membuat gambar open-source.',
        });
      }

      const allowedModels = new Set([
        'black-forest-labs/FLUX.1-schnell',
        'stabilityai/stable-diffusion-xl-base-1.0',
        'black-forest-labs/FLUX.1-dev',
      ]);
      const targetModel = allowedModels.has(model) ? model : 'black-forest-labs/FLUX.1-schnell';

      const clampedW = Math.min(1280, Math.max(512, Math.round(Number(width) || 1024)));
      const clampedH = Math.min(1280, Math.max(512, Math.round(Number(height) || 1024)));

      const hfRes = await fetch(`https://router.huggingface.co/hf-inference/models/${targetModel}`, {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${hfToken}`,
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({
          inputs: cleanPrompt,
          parameters: {
            width: clampedW,
            height: clampedH,
          },
        }),
      });

      if (!hfRes.ok) {
        const errText = await hfRes.text();
        if (hfRes.status === 503) {
          return res.status(503).json({
            error: `Model ${targetModel} sedang dimuat di server Hugging Face. Coba ulangi beberapa detik lagi.`,
          });
        }
        return res.status(hfRes.status).json({
          error: extractReadableError(errText, hfRes.status),
        });
      }

      const contentType = hfRes.headers.get('content-type') || 'image/png';
      const arrayBuf = await hfRes.arrayBuffer();
      const imageBase64 = Buffer.from(arrayBuf).toString('base64');

      return res.json({
        imageBase64,
        mimeType: contentType.startsWith('image/') ? contentType : 'image/png',
        model: targetModel,
      });
    } catch (err: any) {
      console.error('Image API Error:', err);
      return res.status(500).json({
        error: err?.message || 'Gagal menghasilkan gambar dari model open-source.',
      });
    }
  });

  // Mount Vite middleware in dev or serve built assets in production
  const distDir = path.resolve(process.cwd(), 'dist');
  const isProd = process.env.NODE_ENV === 'production' && fs.existsSync(distDir);
  const httpServer = http.createServer(app);

  if (isProd) {
    app.use(express.static(distDir));
    app.get('*', (_req, res) => {
      res.sendFile(path.join(distDir, 'index.html'));
    });
  } else {
    const enableHmr = process.env.ENABLE_HMR === 'true';
    const vite = await createViteServer({
      server: {
        middlewareMode: true,
        hmr: enableHmr ? { server: httpServer } : false,
        ws: enableHmr ? { server: httpServer } : false,
        watch: enableHmr ? {} : null,
      },
      appType: 'spa',
    });

    if (!enableHmr) {
      app.get('/@vite/client', async (_req, res, next) => {
        try {
          const result = await vite.transformRequest('/@vite/client');
          if (!result?.code) {
            return next();
          }
          const safeClientCode = result.code
            .replace(
              'transport.connect(createHMRHandler(handleMessage));',
              '/* Vite HMR WebSocket disabled */'
            )
            .replace(/wsTransport\.send\(data\);/g, 'return;');
          res.setHeader('Content-Type', 'application/javascript');
          res.setHeader('Cache-Control', 'no-cache');
          res.send(safeClientCode);
        } catch {
          next();
        }
      });
    }

    app.use(vite.middlewares);
  }

  const PORT = Number(process.env.PORT) || 3000;
  httpServer.listen(PORT, '0.0.0.0', () => {
    console.log(`Kumpulan AI server running on port ${PORT}`);
  });
}

startServer();
