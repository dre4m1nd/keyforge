/**
 * 额度进度条：已用 / 当前限制，≥80% 变黄、100% 变红。
 * cap 是管理员设定的额度上限，传入时在文案中额外展示。
 */

export function QuotaBar({ used, limit, cap }: { used: number; limit: number; cap?: number }) {
  // limit 为 0 时按 0% 处理，避免除零。
  const percent = limit > 0 ? Math.min(100, Math.round((used / limit) * 100)) : 0;
  const barColor = percent >= 100 ? 'bg-error' : percent >= 80 ? 'bg-warning' : 'bg-primary';
  return (
    <div className="flex min-w-0 flex-col gap-1">
      <div className="h-1.5 w-full overflow-hidden rounded-full bg-base-300">
        <div className={`h-full rounded-full transition-all ${barColor}`} style={{ width: `${percent}%` }} />
      </div>
      <span className="text-[11px] text-base-content/55">
        {used.toLocaleString()} / {limit.toLocaleString()}
        {cap !== undefined ? ` · 上限 ${cap.toLocaleString()}` : ''}
      </span>
    </div>
  );
}
