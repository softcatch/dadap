import { Progress, Tag } from 'antd'
import { CATEGORY_LABEL, STATUS_LABEL, type Category, type Status } from '../api'
import { STATUS_COLOR } from './util'

export const StatusTag = ({ s }: { s: Status }) => <Tag color={STATUS_COLOR[s]}>{STATUS_LABEL[s]}</Tag>

export const CategoryTag = ({ c }: { c: Category | null }) =>
  c ? <Tag color={c === 'ETC' ? 'default' : 'blue'}>{CATEGORY_LABEL[c]}</Tag> : <span className="adm-muted">—</span>

// 신뢰도 막대 + 숫자. 0.6 미만(수동 분류 기준)은 빨강.
export function Conf({ v }: { v: number | null }) {
  if (v == null) return <span className="adm-muted">—</span>
  const low = v < 0.6
  return (
    <span style={{ display: 'inline-flex', alignItems: 'center', gap: 6, color: low ? 'var(--red)' : undefined }}>
      <Progress percent={v * 100} showInfo={false} size={[48, 6]} strokeColor={low ? '#f04452' : '#3182f6'} style={{ margin: 0, width: 48, lineHeight: 1 }} />
      {v.toFixed(2)}
    </span>
  )
}
