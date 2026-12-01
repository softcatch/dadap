import { Tag } from 'antd'
import { CATEGORY_LABEL, STATUS_LABEL, type Category, type Status } from '../api'
import { STATUS_COLOR } from './util'

export const StatusTag = ({ s }: { s: Status }) => <Tag color={STATUS_COLOR[s]}>{STATUS_LABEL[s]}</Tag>

export const CategoryTag = ({ c }: { c: Category | null }) =>
  c ? <Tag color={c === 'ETC' ? 'default' : 'blue'}>{CATEGORY_LABEL[c]}</Tag> : <span className="adm-muted">—</span>
