// 라우트 = docs/overview.md §4. 경로는 바꾸지 않는다.
import { createBrowserRouter, Navigate } from 'react-router-dom'
import LoginPage from './customer/LoginPage'
import ProductsPage from './customer/ProductsPage'
import NewInquiryPage from './customer/NewInquiryPage'
import MyInquiriesPage from './customer/MyInquiriesPage'
import AdminLayout, { AdminHome } from './admin/AdminLayout'
import InboxPage from './admin/InboxPage'
import InquiryDetailPage from './admin/InquiryDetailPage'
import RepairsPage from './admin/RepairsPage'
import KnowledgePage from './admin/KnowledgePage'

export const router = createBrowserRouter([
  { path: '/', element: <Navigate to="/inquiries" replace /> },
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
])
