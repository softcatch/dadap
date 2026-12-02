// 확인한 네이버 상품 화면이 있으면 모델명을 그 화면으로 잇는다.
import type { Product } from '../api'

export default function ProductName({ product }: { product: Pick<Product, 'model' | 'url'> }) {
  if (!product.url) return <b>{product.model}</b>
  return <a href={product.url} target="_blank" rel="noopener noreferrer"><b>{product.model}</b></a>
}
