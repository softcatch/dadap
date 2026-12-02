// /inquiries/new?productId= (구매 전) 또는 ?orderId= (구매 후). 스토어·모델·주문번호는 서버가 채운다.
import { useState, type FormEvent } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom'
import { api } from '../api'
import CustomerShell from './CustomerShell'
import ProductName from './ProductName'
import { delivery } from './OrdersPage'

const MAX = 2000

function NewInquiryForm({ productId, orderId }: { productId?: number; orderId?: number }) {
  const [content, setContent] = useState('')
  const qc = useQueryClient()
  const navigate = useNavigate()
  const products = useQuery({ queryKey: ['products'], queryFn: api.products, enabled: !orderId })
  const orders = useQuery({ queryKey: ['orders'], queryFn: api.orders, enabled: !!orderId })
  const order = orders.data?.find(o => o.id === orderId)
  const product = order ?? products.data?.find(p => p.id === productId)
  const list = orderId ? orders : products
  const create = useMutation({
    mutationFn: () => api.createInquiry(orderId ? { orderId, content: content.trim() } : { productId, content: content.trim() }),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['myInquiries'] }); navigate('/inquiries') },
  })
  const submit = (e: FormEvent) => { e.preventDefault(); if (content.trim()) create.mutate() }
  if (list.isError) return <p className="error" role="alert">{list.error.message}</p>
  if (list.isPending) return <p className="muted">불러오는 중…</p>
  if (!product) return <Navigate to={orderId ? '/orders' : '/products'} replace />

  return (
    <>
      <h1>무엇을 도와드릴까요?</h1>
      <p className="muted" style={{ margin: '8px 0 24px' }}>상담원이 확인 후 답변해요</p>
      <form className="card" onSubmit={submit}>
        <p data-testid="product" style={{ marginBottom: 16 }}><span className="muted">{product.storeName}</span> <ProductName product={product} />{order ? <span className="muted"> · 주문 {order.orderNo} · {delivery(order)}</span> : <span className="muted"> {'kind' in product && product.kind}</span>}</p>
        <div className="field">
          <label htmlFor="content">문의 내용</label>
          <textarea id="content" required maxLength={MAX} value={content} onChange={e => setContent(e.target.value)} />
          <div className="row hint" style={{ justifyContent: 'flex-end' }}><span>{content.length}/{MAX}</span></div>
        </div>
        {create.isError && <p className="error" role="alert">{create.error.message}</p>}
        <button className="btn block" disabled={create.isPending || !content.trim()}>
          {create.isPending ? '보내는 중…' : '문의 남기기'}
        </button>
      </form>
    </>
  )
}

export default function NewInquiryPage() {
  const [sp] = useSearchParams()
  const productId = Number(sp.get('productId')), orderId = Number(sp.get('orderId'))
  return <CustomerShell>{orderId > 0 ? <NewInquiryForm key={`o${orderId}`} orderId={orderId} />
    : productId > 0 ? <NewInquiryForm key={productId} productId={productId} /> : <Navigate to="/products" replace />}</CustomerShell>
}
