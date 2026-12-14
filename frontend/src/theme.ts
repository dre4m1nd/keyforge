import type { ThemeConfig } from 'antd';
import tokens from '../../design/tokens.json';

const color = tokens.color;
const radius = tokens.radius;
const font = tokens.font;

export const themeConfig: ThemeConfig = {
  token: {
    colorPrimary: color.accent.$value,
    colorSuccess: color.success.$value,
    colorWarning: color.warning.$value,
    colorError: color.danger.$value,
    colorBgLayout: color.canvas.$value,
    colorBgContainer: color.surface.$value,
    colorText: color.text.$value,
    colorTextSecondary: color.textMuted.$value,
    colorBorder: color.border.$value,
    borderRadius: Number.parseInt(radius.lg.$value, 10),
    fontFamily: font.family.sans.$value.join(', '),
    fontSize: Number.parseInt(font.size.bodyLarge.$value, 10),
  },
  components: {
    Layout: {
      siderBg: color.sidebar.$value,
      headerBg: color.surface.$value,
      headerHeight: 64,
    },
    Menu: {
      darkItemBg: color.sidebar.$value,
      darkItemColor: color.textFaint.$value,
      darkItemSelectedBg: 'rgba(37, 99, 235, 0.22)',
      darkItemSelectedColor: '#ffffff',
    },
    Table: {
      headerBg: '#fbfcfe',
      rowHoverBg: '#f8fafc',
      cellPaddingBlock: 10,
    },
    Card: { borderRadiusLG: Number.parseInt(radius.xl.$value, 10) },
    Button: {
      borderRadius: Number.parseInt(radius.md.$value, 10),
      controlHeight: 34,
    },
    Tag: { borderRadiusSM: 999 },
  },
};
