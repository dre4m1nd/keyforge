import { Typography } from 'antd';
import type { ReactNode } from 'react';

export function PageHeader({
  eyebrow,
  title,
  description,
  extra,
}: {
  eyebrow: string;
  title: string;
  description?: string;
  extra?: ReactNode;
}) {
  return (
    <div className="kf-page-head">
      <div>
        <p className="kf-eyebrow">{eyebrow}</p>
        <Typography.Title level={1} className="kf-page-title">
          {title}
        </Typography.Title>
        {description ? <Typography.Text type="secondary">{description}</Typography.Text> : null}
      </div>
      {extra ? <div className="kf-actions">{extra}</div> : null}
    </div>
  );
}
