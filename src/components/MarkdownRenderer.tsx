import React, { useState } from 'react';
import { Check, Copy, Play } from 'lucide-react';
import LivePreviewModal from './LivePreviewModal';

interface MarkdownRendererProps {
  content: string;
}

function renderInline(text: string, keyPrefix: string): React.ReactNode[] {
  // Split inline code, bold, italic, and markdown links safely into React nodes
  const pattern = /(`[^`]+`|\*\*[^*]+\*\*|\[[^\]]+\]\(https?:\/\/[^)]+\)|\*[^*\n]+\*)/g;
  const parts = text.split(pattern);

  return parts.map((part, i) => {
    const key = `${keyPrefix}_${i}`;
    if (part.startsWith('`') && part.endsWith('`') && part.length >= 2) {
      return (
        <code
          key={key}
          className="px-1.5 py-0.5 rounded bg-slate-200/75 dark:bg-slate-800 text-sky-700 dark:text-sky-300 font-mono text-[0.85em]"
        >
          {part.slice(1, -1)}
        </code>
      );
    }
    if (part.startsWith('**') && part.endsWith('**') && part.length >= 4) {
      return (
        <strong key={key} className="font-semibold text-slate-950 dark:text-white">
          {part.slice(2, -2)}
        </strong>
      );
    }
    if (part.startsWith('*') && part.endsWith('*') && part.length >= 2) {
      return (
        <em key={key} className="italic">
          {part.slice(1, -1)}
        </em>
      );
    }
    const linkMatch = part.match(/^\[([^\]]+)\]\((https?:\/\/[^)]+)\)$/);
    if (linkMatch) {
      return (
        <a
          key={key}
          href={linkMatch[2]}
          target="_blank"
          rel="noopener noreferrer"
          className="text-sky-600 dark:text-sky-400 underline underline-offset-2 hover:text-sky-500"
        >
          {linkMatch[1]}
        </a>
      );
    }
    return <React.Fragment key={key}>{part}</React.Fragment>;
  });
}

function CodeBlock({
  language,
  code,
  onPreview,
}: {
  language: string;
  code: string;
  onPreview: (code: string, lang: string) => void;
}) {
  const [copied, setCopied] = useState(false);

  const normalizedLang = (language || '').trim().toLowerCase();
  const canPreview =
    normalizedLang === 'html' ||
    normalizedLang === 'htm' ||
    normalizedLang === 'svg' ||
    (!normalizedLang && (code.trim().startsWith('<!doctype') || code.trim().startsWith('<svg')));

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(code);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // Ignore clipboard permission errors
    }
  };

  return (
    <div className="my-3 rounded-xl overflow-hidden border border-slate-300/80 dark:border-slate-700/80 bg-slate-950 text-slate-100">
      <div className="flex items-center justify-between gap-2 px-3.5 py-2 bg-slate-900 border-b border-slate-800 text-xs text-slate-400 font-mono">
        <span>{language || 'kode'}</span>
        <div className="flex items-center gap-1.5 shrink-0">
          {canPreview && (
            <button
              type="button"
              onClick={() => onPreview(code, normalizedLang || 'html')}
              className="flex items-center gap-1 px-2.5 py-1 rounded-md bg-sky-600/90 hover:bg-sky-500 text-white transition-colors whitespace-nowrap shrink-0 cursor-pointer font-sans"
            >
              <Play className="w-3 h-3 fill-current" />
              <span>Pratinjau</span>
            </button>
          )}
          <button
            type="button"
            onClick={handleCopy}
            className="flex items-center gap-1.5 px-2.5 py-1 rounded-md bg-slate-800 hover:bg-slate-700 text-slate-200 transition-colors whitespace-nowrap shrink-0 cursor-pointer font-sans"
          >
            {copied ? (
              <>
                <Check className="w-3.5 h-3.5 text-emerald-400" />
                <span className="text-emerald-300">Disalin</span>
              </>
            ) : (
              <>
                <Copy className="w-3.5 h-3.5" />
                <span>Salin</span>
              </>
            )}
          </button>
        </div>
      </div>
      <pre className="p-3.5 overflow-x-auto font-mono text-[13px] leading-relaxed text-slate-100">
        <code>{code}</code>
      </pre>
    </div>
  );
}

function renderProseBlock(block: string, blockKey: string): React.ReactNode {
  const lines = block.split('\n');
  const elements: React.ReactNode[] = [];
  let i = 0;

  while (i < lines.length) {
    const line = lines[i];
    const trimmed = line.trim();

    if (!trimmed) {
      i++;
      continue;
    }

    // Headings
    const headingMatch = trimmed.match(/^(#{1,3})\s+(.+)$/);
    if (headingMatch) {
      const level = headingMatch[1].length;
      const text = headingMatch[2];
      const cls =
        level === 1
          ? 'text-lg font-semibold mt-4 mb-2 text-slate-950 dark:text-white font-display'
          : level === 2
          ? 'text-base font-semibold mt-3.5 mb-1.5 text-slate-950 dark:text-white font-display'
          : 'text-sm font-semibold mt-3 mb-1 text-slate-900 dark:text-slate-100';
      elements.push(
        <div key={`${blockKey}_h_${i}`} className={cls}>
          {renderInline(text, `${blockKey}_hi_${i}`)}
        </div>
      );
      i++;
      continue;
    }

    // Unordered list
    if (/^[-*•]\s+/.test(trimmed)) {
      const items: string[] = [];
      while (i < lines.length && /^[-*•]\s+/.test(lines[i].trim())) {
        items.push(lines[i].trim().replace(/^[-*•]\s+/, ''));
        i++;
      }
      elements.push(
        <ul key={`${blockKey}_ul_${i}`} className="list-disc pl-5 my-2 space-y-1">
          {items.map((item, idx) => (
            <li key={idx} className="leading-relaxed">
              {renderInline(item, `${blockKey}_uli_${i}_${idx}`)}
            </li>
          ))}
        </ul>
      );
      continue;
    }

    // Ordered list
    if (/^\d+\.\s+/.test(trimmed)) {
      const items: string[] = [];
      while (i < lines.length && /^\d+\.\s+/.test(lines[i].trim())) {
        items.push(lines[i].trim().replace(/^\d+\.\s+/, ''));
        i++;
      }
      elements.push(
        <ol key={`${blockKey}_ol_${i}`} className="list-decimal pl-5 my-2 space-y-1">
          {items.map((item, idx) => (
            <li key={idx} className="leading-relaxed">
              {renderInline(item, `${blockKey}_oli_${i}_${idx}`)}
            </li>
          ))}
        </ol>
      );
      continue;
    }

    // Regular paragraph lines grouped until empty line or list/heading
    const paraLines: string[] = [];
    while (
      i < lines.length &&
      lines[i].trim() !== '' &&
      !/^(#{1,3})\s+/.test(lines[i].trim()) &&
      !/^[-*•]\s+/.test(lines[i].trim()) &&
      !/^\d+\.\s+/.test(lines[i].trim())
    ) {
      paraLines.push(lines[i]);
      i++;
    }
    elements.push(
      <p key={`${blockKey}_p_${i}`} className="my-1.5 leading-relaxed whitespace-pre-wrap">
        {renderInline(paraLines.join('\n'), `${blockKey}_pi_${i}`)}
      </p>
    );
  }

  return <>{elements}</>;
}

export default function MarkdownRenderer({ content }: MarkdownRendererProps) {
  const [preview, setPreview] = useState<{ code: string; lang: string } | null>(null);
  const segments = content.split(/(```[\s\S]*?```)/g);

  return (
    <>
      <div className="text-[14px] sm:text-[15px] leading-relaxed break-words">
        {segments.map((segment, idx) => {
          if (segment.startsWith('```') && segment.endsWith('```')) {
            const inner = segment.slice(3, -3);
            const firstNewline = inner.indexOf('\n');
            const lang = firstNewline !== -1 ? inner.slice(0, firstNewline).trim() : '';
            const code = firstNewline !== -1 ? inner.slice(firstNewline + 1) : inner;
            return (
              <CodeBlock
                key={`cb_${idx}`}
                language={lang}
                code={code}
                onPreview={(c, l) => setPreview({ code: c, lang: l })}
              />
            );
          }
          return (
            <React.Fragment key={`pr_${idx}`}>
              {renderProseBlock(segment, `b_${idx}`)}
            </React.Fragment>
          );
        })}
      </div>

      <LivePreviewModal
        isOpen={Boolean(preview)}
        code={preview?.code || ''}
        language={preview?.lang || 'html'}
        onClose={() => setPreview(null)}
      />
    </>
  );
}
