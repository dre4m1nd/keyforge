/**
 * 浏览器端 Base64 与 UTF-8 文本/字节互转工具。
 * 密码运算接口的明文、密文、签名字段均为 Base64 字符串，页面用这些函数做往返转换。
 */

// 先转二进制字符串再 btoa，避免 btoa 无法直接处理 UTF-8 多字节字符。
export function bytesToBase64(bytes: Uint8Array): string {
  let binary = '';
  bytes.forEach((byte) => {
    binary += String.fromCharCode(byte);
  });
  return btoa(binary);
}

// atob 得到二进制字符串，再逐字节还原为 Uint8Array。
export function base64ToBytes(value: string): Uint8Array {
  const binary = atob(value);
  const bytes = new Uint8Array(binary.length);
  for (let index = 0; index < binary.length; index += 1) {
    bytes[index] = binary.charCodeAt(index);
  }
  return bytes;
}

// 文本按 UTF-8 编码后再 Base64，保证中文等多字节内容正确。
export function textToBase64(value: string): string {
  return bytesToBase64(new TextEncoder().encode(value));
}

// Base64 → 字节 → UTF-8 文本；非法输入会抛异常，由调用方处理。
export function base64ToText(value: string): string {
  return new TextDecoder().decode(base64ToBytes(value));
}
