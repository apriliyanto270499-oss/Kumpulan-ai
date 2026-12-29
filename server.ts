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

  function wrapPcmAsWav(pcm: Buffer, sampleRate = 24000, channels = 1, bitsPerSample = 16): Buffer {
    const byteRate = (sampleRate * channels * bitsPerSample) / 8;
    const blockAlign = (channels * bitsPerSample) / 8;
    const header = Buffer.alloc(44);
    header.write('RIFF', 0);
    header.writeUInt32LE(36 + pcm.length, 4);
    header.write('WAVE', 8);
    header.write('fmt ', 12);
    header.writeUInt32LE(16, 16);
    header.writeUInt16LE(1, 20);
    header.writeUInt16LE(channels, 22);
    header.writeUInt32LE(sampleRate, 24);
    header.writeUInt32LE(byteRate, 28);
    header.writeUInt16LE(blockAlign, 32);
    header.writeUInt16LE(bitsPerSample, 34);
    header.write('data', 36);
    header.writeUInt32LE(pcm.length, 40);
    return Buffer.concat([header, pcm]);
  }

  function formatHfReadableError(raw: string, status: number, fallbackLabel = 'Hugging Face'): string {
    const base = extractReadableError(raw, status);
    const lower = `${raw} ${base}`.toLowerCase();
    if (status === 401) {
      return 'Token Hugging Face tidak valid (HTTP 401). Periksa kembali token hf_... di Pusat Kunci API.';
    }
    if (status === 403 && (lower.includes('permission') || lower.includes('inference') || lower.includes('scope'))) {
      return 'Token Hugging Face belum memiliki izin Inference Providers. Buka huggingface.co/settings/tokens, buat/edit token Fine-grained, lalu aktifkan "Make calls to Inference Providers".';
    }
    if (status === 402) {
      return 'Kredit gratis bulanan Hugging Face Inference habis (HTTP 402). Gunakan mode Gemini (Gratis bawaan) di Studio ini sebagai gantinya.';
    }
    if (status === 503) {
      return `${fallbackLabel} sedang memuat model. Tunggu beberapa detik lalu coba ulangi.`;
    }
    return base || `Kesalahan ${fallbackLabel} (HTTP ${status}).`;
  }

  interface HfProviderRoute {
    provider: string;
    providerId: string;
  }

  async function resolveHfProviderRoutes(modelId: string, token: string): Promise<HfProviderRoute[]> {
    try {
      const r = await fetch(`https://huggingface.co/api/models/${modelId}?expand[]=inferenceProviderMapping`, {
        headers: token ? { Authorization: `Bearer ${token}` } : {},
      });
      if (!r.ok) return [];
      const data: any = await r.json();
      const mapping = data?.inferenceProviderMapping;
      if (!mapping || typeof mapping !== 'object') return [];
      const priority = ['fal-ai', 'deepinfra', 'together', 'replicate', 'wavespeed', 'hf-inference'];
      const routes: HfProviderRoute[] = [];
      for (const [prov, info] of Object.entries<any>(mapping)) {
        if (info?.status === 'live' && typeof info?.providerId === 'string' && info.providerId.trim()) {
          routes.push({ provider: prov, providerId: info.providerId.trim() });
        }
      }
      routes.sort((a, b) => {
        const ia = priority.indexOf(a.provider);
        const ib = priority.indexOf(b.provider);
        return (ia === -1 ? 99 : ia) - (ib === -1 ? 99 : ib);
      });
      return routes;
    } catch {
      return [];
    }
  }

  async function downloadBinaryUrl(url: string, fallbackMime: string): Promise<{ buffer: Buffer; mimeType: string }> {
    const r = await fetch(url);
    if (!r.ok) {
      throw new Error(`Gagal mengunduh hasil media (${r.status}).`);
    }
    const mimeType = r.headers.get('content-type') || fallbackMime;
    const buffer = Buffer.from(await r.arrayBuffer());
    return { buffer, mimeType };
  }

  // Text-to-Speech endpoint (Gemini 3.8/2.5 TTS built-in + Open-Source Kokoro-82M via Hugging Face Inference Providers)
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

        const kokoroVoice = voice && /^[a-z]{2}_[a-z]+$/i.test(voice) ? voice : 'af_heart';
        const discovered = await resolveHfProviderRoutes('hexgrad/Kokoro-82M', hfToken);
        const candidates: HfProviderRoute[] = [
          ...discovered,
          { provider: 'deepinfra', providerId: 'hexgrad/Kokoro-82M' },
          { provider: 'fal-ai', providerId: 'fal-ai/kokoro/american-english' },
          { provider: 'together', providerId: 'hexgrad/kokoro-82m' },
        ].filter((item, idx, arr) => arr.findIndex((x) => x.provider === item.provider) === idx);

        let lastStatus = 500;
        let lastErr = 'Gagal menghubungi server Kokoro-82M.';

        for (const route of candidates) {
          try {
            if (route.provider === 'deepinfra' || route.provider === 'together') {
              const r = await fetch(`https://router.huggingface.co/${route.provider}/v1/audio/speech`, {
                method: 'POST',
                headers: {
                  Authorization: `Bearer ${hfToken}`,
                  'Content-Type': 'application/json',
                },
                body: JSON.stringify({
                  model: route.providerId,
                  input: cleanText,
                  voice: kokoroVoice,
                  response_format: 'mp3',
                }),
              });
              if (r.ok) {
                const ct = r.headers.get('content-type') || 'audio/mpeg';
                if (!ct.includes('application/json')) {
                  const buf = Buffer.from(await r.arrayBuffer());
                  if (buf.length > 0) {
                    return res.json({
                      audioBase64: buf.toString('base64'),
                      mimeType: ct.startsWith('audio/') ? ct : 'audio/mpeg',
                      engine: 'kokoro',
                    });
                  }
                }
              }
              lastStatus = r.status;
              lastErr = formatHfReadableError(await r.text(), r.status, 'Kokoro-82M');
              if (r.status === 401 || r.status === 402 || r.status === 403) break;
            } else if (route.provider === 'fal-ai') {
              const r = await fetch(`https://router.huggingface.co/fal-ai/${route.providerId}`, {
                method: 'POST',
                headers: {
                  Authorization: `Bearer ${hfToken}`,
                  'Content-Type': 'application/json',
                },
                body: JSON.stringify({
                  prompt: cleanText,
                  voice: kokoroVoice,
                }),
              });
              if (r.ok) {
                const ct = r.headers.get('content-type') || '';
                if (ct.includes('application/json')) {
                  const data: any = await r.json();
                  const audioUrl = data?.audio?.url || data?.audio_url || data?.url;
                  if (typeof audioUrl === 'string' && audioUrl.startsWith('http')) {
                    const dl = await downloadBinaryUrl(audioUrl, data?.audio?.content_type || 'audio/wav');
                    return res.json({
                      audioBase64: dl.buffer.toString('base64'),
                      mimeType: dl.mimeType,
                      engine: 'kokoro',
                    });
                  }
                } else {
                  const buf = Buffer.from(await r.arrayBuffer());
                  if (buf.length > 0) {
                    return res.json({
                      audioBase64: buf.toString('base64'),
                      mimeType: ct.startsWith('audio/') ? ct : 'audio/wav',
                      engine: 'kokoro',
                    });
                  }
                }
              } else {
                lastStatus = r.status;
                lastErr = formatHfReadableError(await r.text(), r.status, 'Kokoro-82M');
                if (r.status === 401 || r.status === 402 || r.status === 403) break;
              }
            } else if (route.provider === 'replicate') {
              const r = await fetch(`https://router.huggingface.co/replicate/v1/models/${route.providerId}/predictions`, {
                method: 'POST',
                headers: {
                  Authorization: `Bearer ${hfToken}`,
                  'Content-Type': 'application/json',
                  Prefer: 'wait',
                },
                body: JSON.stringify({
                  input: { text: cleanText, voice: kokoroVoice },
                }),
              });
              if (r.ok) {
                const data: any = await r.json();
                const outUrl = Array.isArray(data?.output) ? data.output[0] : data?.output;
                if (typeof outUrl === 'string' && outUrl.startsWith('http')) {
                  const dl = await downloadBinaryUrl(outUrl, 'audio/wav');
                  return res.json({
                    audioBase64: dl.buffer.toString('base64'),
                    mimeType: dl.mimeType,
                    engine: 'kokoro',
                  });
                }
              } else {
                lastStatus = r.status;
                lastErr = formatHfReadableError(await r.text(), r.status, 'Kokoro-82M');
                if (r.status === 401 || r.status === 402 || r.status === 403) break;
              }
            }
          } catch (err: any) {
            lastErr = err?.message || lastErr;
          }
        }

        return res.status(lastStatus >= 400 ? lastStatus : 502).json({ error: lastErr });
      }

      // Gemini TTS requires either user key or server GEMINI_API_KEY
      const effectiveKey = userGeminiKey || (process.env.GEMINI_API_KEY || '').trim();
      if (!effectiveKey) {
        return res.status(400).json({ error: 'Kunci API Gemini belum tersedia. Tambahkan kunci Gemini gratis di Pusat Kunci API.' });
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

        try {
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
            throw new Error('Gemini TTS tidak mengembalikan data audio.');
          }
          const rawMime = audio.mime_type || 'audio/wav';
          if (rawMime.toLowerCase().includes('l16') || rawMime.toLowerCase().includes('pcm')) {
            const rateMatch = rawMime.match(/rate=(\d+)/i);
            const rate = rateMatch ? Number(rateMatch[1]) : 24000;
            const wav = wrapPcmAsWav(Buffer.from(audio.data, 'base64'), rate);
            return res.json({ audioBase64: wav.toString('base64'), mimeType: 'audio/wav', engine: 'gemini-dialogue' });
          }
          return res.json({
            audioBase64: audio.data,
            mimeType: rawMime,
            engine: 'gemini-dialogue',
          });
        } catch (primaryErr) {
          // Public AI Studio API Key fallback: gemini-2.5-flash-preview-tts multiSpeakerVoiceConfig
          const scriptText = lines
            .map((l) => `${l.speaker.trim() || 'Pembicara'}: ${l.text.trim()}`)
            .join('\n');
          const speakerConfigs = Array.from(uniqueSpeakers.entries()).slice(0, 2).map(([speaker, spVoice]) => ({
            speaker,
            voiceConfig: { prebuiltVoiceConfig: { voiceName: spVoice || 'Kore' } },
          }));
          const fallbackRes = await fetch(
            `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent?key=${effectiveKey}`,
            {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({
                contents: [{ parts: [{ text: `Bacakan percakapan berikut secara natural:\n${scriptText}` }] }],
                generationConfig: {
                  responseModalities: ['AUDIO'],
                  speechConfig: {
                    multiSpeakerVoiceConfig: { speakerVoiceConfigs: speakerConfigs },
                  },
                },
              }),
            }
          );
          if (!fallbackRes.ok) {
            throw primaryErr;
          }
          const fData: any = await fallbackRes.json();
          const inline = fData?.candidates?.[0]?.content?.parts?.find((p: any) => p?.inlineData || p?.inline_data);
          const inlineObj = inline?.inlineData || inline?.inline_data;
          if (!inlineObj?.data) throw primaryErr;
          const mime = inlineObj.mimeType || inlineObj.mime_type || 'audio/L16;rate=24000';
          if (mime.toLowerCase().includes('l16') || mime.toLowerCase().includes('pcm')) {
            const rateMatch = mime.match(/rate=(\d+)/i);
            const wav = wrapPcmAsWav(Buffer.from(inlineObj.data, 'base64'), rateMatch ? Number(rateMatch[1]) : 24000);
            return res.json({ audioBase64: wav.toString('base64'), mimeType: 'audio/wav', engine: 'gemini-dialogue' });
          }
          return res.json({ audioBase64: inlineObj.data, mimeType: mime, engine: 'gemini-dialogue' });
        }
      }

      // Default: Single speaker Gemini 3.8 Flash Lite TTS with fallback to public Gemini 2.5 Flash Preview TTS
      const cleanText = text.trim();
      if (!cleanText) {
        return res.status(400).json({ error: 'Masukkan teks yang ingin diubah menjadi suara.' });
      }

      try {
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
          throw new Error('Gemini TTS tidak mengembalikan data audio.');
        }
        const rawMime = audio.mime_type || 'audio/wav';
        if (rawMime.toLowerCase().includes('l16') || rawMime.toLowerCase().includes('pcm')) {
          const rateMatch = rawMime.match(/rate=(\d+)/i);
          const wav = wrapPcmAsWav(Buffer.from(audio.data, 'base64'), rateMatch ? Number(rateMatch[1]) : 24000);
          return res.json({ audioBase64: wav.toString('base64'), mimeType: 'audio/wav', engine: 'gemini-lite' });
        }
        return res.json({
          audioBase64: audio.data,
          mimeType: rawMime,
          engine: 'gemini-lite',
        });
      } catch (primaryErr) {
        const promptText = style.trim() ? `Bacakan dengan gaya (${style.trim()}): ${cleanText}` : cleanText;
        const fallbackRes = await fetch(
          `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent?key=${effectiveKey}`,
          {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
              contents: [{ parts: [{ text: promptText }] }],
              generationConfig: {
                responseModalities: ['AUDIO'],
                speechConfig: {
                  voiceConfig: { prebuiltVoiceConfig: { voiceName: voice || 'Kore' } },
                },
              },
            }),
          }
        );
        if (!fallbackRes.ok) {
          throw primaryErr;
        }
        const fData: any = await fallbackRes.json();
        const inline = fData?.candidates?.[0]?.content?.parts?.find((p: any) => p?.inlineData || p?.inline_data);
        const inlineObj = inline?.inlineData || inline?.inline_data;
        if (!inlineObj?.data) throw primaryErr;
        const mime = inlineObj.mimeType || inlineObj.mime_type || 'audio/L16;rate=24000';
        if (mime.toLowerCase().includes('l16') || mime.toLowerCase().includes('pcm')) {
          const rateMatch = mime.match(/rate=(\d+)/i);
          const wav = wrapPcmAsWav(Buffer.from(inlineObj.data, 'base64'), rateMatch ? Number(rateMatch[1]) : 24000);
          return res.json({ audioBase64: wav.toString('base64'), mimeType: 'audio/wav', engine: 'gemini-lite' });
        }
        return res.json({ audioBase64: inlineObj.data, mimeType: mime, engine: 'gemini-lite' });
      }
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

  // Open-Source Text-to-Video endpoint via Hugging Face Inference Providers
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
          error: 'Token Hugging Face belum diisi. Buka Pusat Kunci API lalu masukkan token gratis (hf_...) untuk menjalankan model video open-source.',
        });
      }

      const allowedModels = new Set([
        'Wan-AI/Wan2.2-TI2V-5B',
        'Lightricks/LTX-Video',
        'THUDM/CogVideoX-5b',
        'tencent/HunyuanVideo',
      ]);
      const targetModel = allowedModels.has(model) ? model : 'Wan-AI/Wan2.2-TI2V-5B';
      const routes = await resolveHfProviderRoutes(targetModel, hfToken);
      const candidates: HfProviderRoute[] = [
        ...routes,
        { provider: 'fal-ai', providerId: targetModel },
        { provider: 'hf-inference', providerId: targetModel },
      ].filter((item, idx, arr) => arr.findIndex((x) => x.provider === item.provider) === idx);

      let lastStatus = 500;
      let lastErr = 'Gagal menghubungi endpoint video open-source.';

      for (const route of candidates) {
        try {
          if (route.provider === 'fal-ai') {
            const r = await fetch(`https://router.huggingface.co/fal-ai/${route.providerId}`, {
              method: 'POST',
              headers: {
                Authorization: `Bearer ${hfToken}`,
                'Content-Type': 'application/json',
              },
              body: JSON.stringify({ prompt: cleanPrompt }),
            });
            if (r.ok) {
              const ct = r.headers.get('content-type') || '';
              if (ct.includes('application/json')) {
                const data: any = await r.json();
                const vidUrl = data?.video?.url || data?.url;
                if (typeof vidUrl === 'string' && vidUrl.startsWith('http')) {
                  const dl = await downloadBinaryUrl(vidUrl, 'video/mp4');
                  return res.json({ videoBase64: dl.buffer.toString('base64'), mimeType: dl.mimeType, model: targetModel });
                }
              }
            }
            lastStatus = r.status;
            lastErr = formatHfReadableError(await r.text(), r.status, targetModel);
            if (r.status === 401 || r.status === 402 || r.status === 403) break;
          } else if (route.provider === 'replicate') {
            const r = await fetch(`https://router.huggingface.co/replicate/v1/models/${route.providerId}/predictions`, {
              method: 'POST',
              headers: {
                Authorization: `Bearer ${hfToken}`,
                'Content-Type': 'application/json',
                Prefer: 'wait',
              },
              body: JSON.stringify({ input: { prompt: cleanPrompt } }),
            });
            if (r.ok) {
              const data: any = await r.json();
              const outUrl = Array.isArray(data?.output) ? data.output[0] : data?.output;
              if (typeof outUrl === 'string' && outUrl.startsWith('http')) {
                const dl = await downloadBinaryUrl(outUrl, 'video/mp4');
                return res.json({ videoBase64: dl.buffer.toString('base64'), mimeType: dl.mimeType, model: targetModel });
              }
            }
            lastStatus = r.status;
            lastErr = formatHfReadableError(await r.text(), r.status, targetModel);
            if (r.status === 401 || r.status === 402 || r.status === 403) break;
          } else {
            const r = await fetch(`https://router.huggingface.co/hf-inference/models/${route.providerId}`, {
              method: 'POST',
              headers: {
                Authorization: `Bearer ${hfToken}`,
                'Content-Type': 'application/json',
              },
              body: JSON.stringify({ inputs: cleanPrompt }),
            });
            if (r.ok) {
              const contentType = r.headers.get('content-type') || 'video/mp4';
              const buf = Buffer.from(await r.arrayBuffer());
              return res.json({
                videoBase64: buf.toString('base64'),
                mimeType: contentType.startsWith('video/') ? contentType : 'video/mp4',
                model: targetModel,
              });
            }
            lastStatus = r.status;
            lastErr = formatHfReadableError(await r.text(), r.status, targetModel);
            if (r.status === 401 || r.status === 402 || r.status === 403) break;
          }
        } catch (err: any) {
          lastErr = err?.message || lastErr;
        }
      }

      return res.status(lastStatus >= 400 ? lastStatus : 502).json({ error: lastErr });
    } catch (err: any) {
      console.error('Video API Error:', err);
      return res.status(500).json({
        error: err?.message || 'Gagal menghubungi endpoint video open-source.',
      });
    }
  });

  // Text-to-Image endpoint (Gemini 3.1/2.5 Image + Open-Source Hugging Face Inference Providers)
  app.post('/api/generate-image', async (req, res) => {
    try {
      const {
        model = 'black-forest-labs/FLUX.1-schnell',
        prompt,
        width = 1024,
        height = 1024,
        aspectRatio,
      } = req.body as {
        model?: string;
        prompt?: string;
        width?: number;
        height?: number;
        aspectRatio?: string;
      };

      const cleanPrompt = (prompt || '').trim();
      if (!cleanPrompt) {
        return res.status(400).json({ error: 'Masukkan deskripsi gambar terlebih dahulu.' });
      }

      const clampedW = Math.min(1280, Math.max(512, Math.round(Number(width) || 1024)));
      const clampedH = Math.min(1280, Math.max(512, Math.round(Number(height) || 1024)));
      const derivedAspect =
        aspectRatio ||
        (clampedW > clampedH ? (Math.abs(clampedW / clampedH - 4 / 3) < 0.15 ? '4:3' : '16:9') : clampedH > clampedW ? '9:16' : '1:1');

      const userGeminiKey = getHeaderString(req.headers['x-gemini-key']);
      const hfToken = getHeaderString(req.headers['x-hf-token']);

      // Gemini native image generation
      if (model === 'gemini-image' || model === 'gemini-3.1-flash-lite-image' || model === 'gemini-2.5-flash-image') {
        const effectiveGeminiKey = userGeminiKey || (process.env.GEMINI_API_KEY || '').trim();
        if (!effectiveGeminiKey) {
          return res.status(400).json({
            error: 'Kunci API Gemini belum tersedia. Masukkan kunci Gemini gratis di Pusat Kunci API atau pilih model Hugging Face.',
          });
        }
        try {
          const client = new GoogleGenAI({
            apiKey: effectiveGeminiKey,
            httpOptions: { headers: { 'User-Agent': 'aistudio-build' } },
          });
          const interaction = await client.interactions.create({
            model: 'gemini-3.1-flash-lite-image',
            input: cleanPrompt,
            response_format: {
              type: 'image',
              aspect_ratio: derivedAspect as any,
            },
            store: false,
          });
          const img = interaction.output_image;
          if (!img?.data) {
            throw new Error('Gemini tidak mengembalikan data gambar.');
          }
          return res.json({
            imageBase64: img.data,
            mimeType: img.mime_type || 'image/png',
            model: 'gemini-3.1-flash-lite-image',
          });
        } catch (geminiErr) {
          // Fallback to public Gemini 2.5 Flash Image REST API for user AIza keys
          const gRes = await fetch(
            `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-image:generateContent?key=${effectiveGeminiKey}`,
            {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              body: JSON.stringify({
                contents: [{ parts: [{ text: cleanPrompt }] }],
                generationConfig: {
                  responseModalities: ['TEXT', 'IMAGE'],
                  imageConfig: { aspectRatio: derivedAspect },
                },
              }),
            }
          );
          if (!gRes.ok) {
            const errTxt = await gRes.text();
            return res.status(gRes.status).json({
              error: extractReadableError(errTxt, gRes.status),
            });
          }
          const gData: any = await gRes.json();
          const parts = gData?.candidates?.[0]?.content?.parts || [];
          const imgPart = parts.find((p: any) => (p?.inlineData?.data || p?.inline_data?.data));
          const inlineObj = imgPart?.inlineData || imgPart?.inline_data;
          if (!inlineObj?.data) {
            throw geminiErr;
          }
          return res.json({
            imageBase64: inlineObj.data,
            mimeType: inlineObj.mimeType || inlineObj.mime_type || 'image/png',
            model: 'gemini-2.5-flash-image',
          });
        }
      }

      // Open-Source Hugging Face Inference Providers
      if (!hfToken) {
        return res.status(400).json({
          error: 'Token Hugging Face belum diisi. Buka Pusat Kunci API untuk mengisi token gratis (hf_...) atau pilih mode Gemini Image.',
        });
      }

      const allowedModels = new Set([
        'black-forest-labs/FLUX.1-schnell',
        'stabilityai/stable-diffusion-xl-base-1.0',
        'black-forest-labs/FLUX.1-dev',
      ]);
      const targetModel = allowedModels.has(model) ? model : 'black-forest-labs/FLUX.1-schnell';

      const defaultRouteByModel: Record<string, HfProviderRoute[]> = {
        'black-forest-labs/FLUX.1-schnell': [
          { provider: 'fal-ai', providerId: 'fal-ai/flux/schnell' },
          { provider: 'replicate', providerId: 'black-forest-labs/flux-schnell' },
        ],
        'stabilityai/stable-diffusion-xl-base-1.0': [
          { provider: 'fal-ai', providerId: 'fal-ai/fast-sdxl' },
        ],
        'black-forest-labs/FLUX.1-dev': [
          { provider: 'fal-ai', providerId: 'fal-ai/flux/dev' },
          { provider: 'replicate', providerId: 'black-forest-labs/flux-dev' },
        ],
      };

      const discovered = await resolveHfProviderRoutes(targetModel, hfToken);
      const candidates: HfProviderRoute[] = [
        ...discovered,
        ...(defaultRouteByModel[targetModel] || []),
      ].filter((item, idx, arr) => arr.findIndex((x) => x.provider === item.provider) === idx);

      let lastStatus = 502;
      let lastErr = `Gagal menghasilkan gambar dari ${targetModel}.`;

      for (const route of candidates) {
        try {
          if (route.provider === 'fal-ai') {
            const falRes = await fetch(`https://router.huggingface.co/fal-ai/${route.providerId}`, {
              method: 'POST',
              headers: {
                Authorization: `Bearer ${hfToken}`,
                'Content-Type': 'application/json',
              },
              body: JSON.stringify({
                prompt: cleanPrompt,
                image_size: { width: clampedW, height: clampedH },
              }),
            });
            if (falRes.ok) {
              const ct = falRes.headers.get('content-type') || '';
              if (ct.includes('application/json')) {
                const data: any = await falRes.json();
                const firstImg = Array.isArray(data?.images) ? data.images[0] : data?.image;
                const imgUrl = firstImg?.url || data?.url;
                if (typeof imgUrl === 'string' && imgUrl.startsWith('http')) {
                  const dl = await downloadBinaryUrl(imgUrl, firstImg?.content_type || 'image/jpeg');
                  return res.json({
                    imageBase64: dl.buffer.toString('base64'),
                    mimeType: dl.mimeType,
                    model: targetModel,
                  });
                }
              } else {
                const buf = Buffer.from(await falRes.arrayBuffer());
                if (buf.length > 0) {
                  return res.json({
                    imageBase64: buf.toString('base64'),
                    mimeType: ct.startsWith('image/') ? ct : 'image/png',
                    model: targetModel,
                  });
                }
              }
            } else {
              lastStatus = falRes.status;
              lastErr = formatHfReadableError(await falRes.text(), falRes.status, targetModel);
              if (falRes.status === 401 || falRes.status === 402 || falRes.status === 403) break;
            }
          } else if (route.provider === 'replicate') {
            const repRes = await fetch(`https://router.huggingface.co/replicate/v1/models/${route.providerId}/predictions`, {
              method: 'POST',
              headers: {
                Authorization: `Bearer ${hfToken}`,
                'Content-Type': 'application/json',
                Prefer: 'wait',
              },
              body: JSON.stringify({
                input: {
                  prompt: cleanPrompt,
                  aspect_ratio: derivedAspect,
                },
              }),
            });
            if (repRes.ok) {
              const data: any = await repRes.json();
              const outUrl = Array.isArray(data?.output) ? data.output[0] : data?.output;
              if (typeof outUrl === 'string' && outUrl.startsWith('http')) {
                const dl = await downloadBinaryUrl(outUrl, 'image/webp');
                return res.json({
                  imageBase64: dl.buffer.toString('base64'),
                  mimeType: dl.mimeType,
                  model: targetModel,
                });
              }
            } else {
              lastStatus = repRes.status;
              lastErr = formatHfReadableError(await repRes.text(), repRes.status, targetModel);
              if (repRes.status === 401 || repRes.status === 402 || repRes.status === 403) break;
            }
          } else if (route.provider === 'wavespeed') {
            const wsRes = await fetch(`https://router.huggingface.co/wavespeed/api/v3/${route.providerId}`, {
              method: 'POST',
              headers: {
                Authorization: `Bearer ${hfToken}`,
                'Content-Type': 'application/json',
              },
              body: JSON.stringify({
                prompt: cleanPrompt,
                size: `${clampedW}*${clampedH}`,
                enable_sync_mode: true,
              }),
            });
            if (wsRes.ok) {
              const data: any = await wsRes.json();
              const outUrl = data?.data?.outputs?.[0] || data?.outputs?.[0];
              if (typeof outUrl === 'string' && outUrl.startsWith('http')) {
                const dl = await downloadBinaryUrl(outUrl, 'image/jpeg');
                return res.json({
                  imageBase64: dl.buffer.toString('base64'),
                  mimeType: dl.mimeType,
                  model: targetModel,
                });
              }
            } else {
              lastStatus = wsRes.status;
              lastErr = formatHfReadableError(await wsRes.text(), wsRes.status, targetModel);
              if (wsRes.status === 401 || wsRes.status === 402 || wsRes.status === 403) break;
            }
          } else if (route.provider === 'hf-inference') {
            const hfRes = await fetch(`https://router.huggingface.co/hf-inference/models/${route.providerId}`, {
              method: 'POST',
              headers: {
                Authorization: `Bearer ${hfToken}`,
                'Content-Type': 'application/json',
              },
              body: JSON.stringify({
                inputs: cleanPrompt,
                parameters: { width: clampedW, height: clampedH },
              }),
            });
            if (hfRes.ok) {
              const contentType = hfRes.headers.get('content-type') || 'image/png';
              const buf = Buffer.from(await hfRes.arrayBuffer());
              return res.json({
                imageBase64: buf.toString('base64'),
                mimeType: contentType.startsWith('image/') ? contentType : 'image/png',
                model: targetModel,
              });
            }
            lastStatus = hfRes.status;
            lastErr = formatHfReadableError(await hfRes.text(), hfRes.status, targetModel);
          }
        } catch (err: any) {
          lastErr = err?.message || lastErr;
        }
      }

      return res.status(lastStatus >= 400 ? lastStatus : 502).json({ error: lastErr });
    } catch (err: any) {
      console.error('Image API Error:', err);
      return res.status(500).json({
        error: err?.message || 'Gagal menghasilkan gambar.',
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
