// /orders — 내 주문. 받은 상품에 대한 문의는 여기서 시작한다(상품·주문번호·수령일은 서버가 채운다).
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { api, type Order } from '../api'
import CustomerShell from './CustomerShell'
import ProductName from './ProductName'

export const delivery = (o: Pick<Order, 'deliveredOn' | 'daysSinceDelivery'>) =>
  o.deliveredOn ? `${o.deliveredOn} 수령 · ${o.daysSinceDelivery}일 지남` : '배송 중'

function OrderList() {
  const q = useQuery({ queryKey: ['orders'], queryFn: api.orders })
  if (q.isPending) return <p className="muted">불러오는 중…</p>
  if (q.isError) return <p className="error" role="alert">{q.error.message}</p>
  return (
    <>
      <h1 style={{ marginBottom: 16 }}>받은 상품에 문제가 있나요?</h1>
      <div className="card">
        {q.data.length === 0 && <p className="muted">주문 내역이 없어요.</p>}
        {q.data.map(o => (
          <article key={o.id} className="list-item row between">
            <div>
              <span className="muted">{o.storeName}</span> <ProductName product={o} />
              <div className="muted" style={{ fontSize: 13, marginTop: 4 }}>주문 {o.orderNo} · {delivery(o)}</div>
            </div>
            <Link className="btn ghost sm" to={`/inquiries/new?orderId=${o.id}`} aria-label={`${o.model} 주문 문의하기`}>문의하기</Link>
          </article>
        ))}
      </div>
      <p className="muted" style={{ marginTop: 16 }}>사기 전에 궁금한 점은 <Link to="/products">상품 문의</Link>에서 남겨 주세요.</p>
    </>
  )
}

export default function OrdersPage() {
  return <CustomerShell><OrderList /></CustomerShell>
}
