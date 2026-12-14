import { Button, message, Typography } from 'antd';

export function CodeBlock({
  value,
  label = '输出',
  empty = '尚未执行。',
}: {
  value: string;
  label?: string;
  empty?: string;
}) {
  const [messageApi, contextHolder] = message.useMessage();

  async function copy() {
    try {
      await navigator.clipboard.writeText(value);
      messageApi.success('已复制到剪贴板');
    } catch {
      messageApi.error('复制失败，请手动选择文本');
    }
  }

  return (
    <div className="kf-code-wrap">
      {contextHolder}
      <div className="kf-code-head">
        <Typography.Text className="kf-code-label">{label}</Typography.Text>
        <Button size="small" onClick={copy} disabled={!value}>
          复制
        </Button>
      </div>
      <pre className="kf-code">{value || empty}</pre>
    </div>
  );
}
