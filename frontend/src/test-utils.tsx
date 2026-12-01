import { render } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import LoginPage from './customer/LoginPage'
import ProductsPage from './customer/ProductsPage'
import NewInquiryPage from './customer/NewInquiryPage'
import MyInquiriesPage from './customer/MyInquiriesPage'
import AdminLayout, { AdminHome } from './admin/AdminLayout'
import InboxPage from './admin/InboxPage'
import InquiryDetailPage from './admin/InquiryDetailPage'
import RepairsPage from './admin/RepairsPage'
import KnowledgePage from './admin/KnowledgePage'

// router.tsx와 같은 경로 구성을 메모리 라우터로 띄운다(router.tsx는 브라우저 라우터 인스턴스만 내보낸다).
export function renderAt(path: string) {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false }, mutations: { retry: false } } })
  const router = createMemoryRouter([
    { path: '/login', element: <LoginPage /> },
    { path: '/products', element: <ProductsPage /> },
    { path: '/inquiries/new', element: <NewInquiryPage /> },
    { path: '/inquiries', element: <MyInquiriesPage /> },
    {
      path: '/admin', element: <AdminLayout />, children: [
        { index: true, element: <AdminHome /> },
        { path: 'inbox', element: <InboxPage /> },
        { path: 'inquiries/:id', element: <InquiryDetailPage /> },
        { path: 'repairs', element: <RepairsPage /> },
        { path: 'knowledge', element: <KnowledgePage /> },
      ],
    },
  ], { initialEntries: [path] })
  render(<QueryClientProvider client={qc}><RouterProvider router={router} /></QueryClientProvider>)
  return { where: () => router.state.location.pathname }
}
