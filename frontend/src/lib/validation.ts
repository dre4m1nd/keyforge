/**
 * 前端表单校验，与后端口令策略保持一致（后端仍是最终裁决方）。
 * 规则：≥10 位、不含空格、不等于用户名、大写/小写/数字/符号至少三类。
 */

export function passwordPolicyError(username: string, password: string): string | null {
  if (!password) {
    return '请输入口令';
  }
  if (password.length < 10) {
    return '口令至少 10 个字符';
  }
  if (password === username) {
    return '口令不能与用户名相同';
  }
  if (/\s/.test(password)) {
    return '口令不能包含空格';
  }
  const classes = [/[A-Z]/, /[a-z]/, /[0-9]/, /[^A-Za-z0-9]/].filter((pattern) =>
    pattern.test(password),
  ).length;
  if (classes < 3) {
    return '需包含大写、小写、数字、符号中至少三类';
  }
  return null;
}

// 用户名：3–32 位字母、数字、点、下划线或连字符。
export function usernameError(username: string): string | null {
  if (!username) {
    return '请输入用户名';
  }
  if (!/^[A-Za-z0-9._-]{3,32}$/.test(username)) {
    return '用户名需为 3–32 位字母、数字、点、下划线或连字符';
  }
  return null;
}
