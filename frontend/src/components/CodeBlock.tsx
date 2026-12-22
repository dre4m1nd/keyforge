/**
 * 只读代码/结果展示块：等宽字体、可滚动、右上角一键复制。
 * 用于密码运算输出、接入示例等场景；空值时展示占位文案。
 */

import { Check, Copy } from '@phosphor-icons/react';
import { useState } from 'react';

export function CodeBlock({
  value,
  label = '输出',
  empty = '尚未执行。',
  minHeight = 140,
}: {
  value: string;
  label?: string;
  empty?: string;
  minHeight?: number;
}) {
  // 复制成功后短暂显示对勾；剪贴板 API 失败时保持未复制状态，不弹错。
  const [copied, setCopied] = useState(false);

  async function copy() {
    try {
      await navigator.clipboard.writeText(value);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1600);
    } catch {
      setCopied(false);
    }
  }

  return (
    <div className="overflow-hidden rounded-xl bg-neutral">
      <div className="flex items-center justify-between border-b border-white/10 px-3 py-2">
        <span className="text-[11px] font-semibold uppercase tracking-wider text-cyan-300">{label}</span>
        <button
          type="button"
          className="btn btn-ghost btn-xs gap-1 text-neutral-content/80 hover:bg-white/10"
          onClick={copy}
          disabled={!value}
          aria-label="复制输出"
        >
          {copied ? <Check size={14} weight="bold" /> : <Copy size={14} />}
          {copied ? '已复制' : '复制'}
        </button>
      </div>
      <pre className="kf-code m-0 overflow-auto p-3 text-neutral-content" style={{ minHeight }}>
        {value || empty}
      </pre>
    </div>
  );
}
