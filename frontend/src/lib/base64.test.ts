// Base64 工具测试：UTF-8 文本/空串往返、任意字节往返、标准字母表（非 URL-safe）。
import { describe, expect, it } from 'vitest';
import { base64ToBytes, base64ToText, bytesToBase64, textToBase64 } from './base64';

describe('base64', () => {
  it('round-trips UTF-8 text and empty input', () => {
    for (const value of ['hello keyforge', '中文 + 符号 !@#', '']) {
      expect(base64ToText(textToBase64(value))).toBe(value);
    }
  });

  it('round-trips arbitrary bytes', () => {
    const bytes = new Uint8Array([0, 1, 2, 127, 128, 255]);
    expect(Array.from(base64ToBytes(bytesToBase64(bytes)))).toEqual(Array.from(bytes));
  });

  it('does not use URL-safe alphabet for standard payloads', () => {
    expect(textToBase64('hello keyforge')).toBe('aGVsbG8ga2V5Zm9yZ2U=');
  });
});
