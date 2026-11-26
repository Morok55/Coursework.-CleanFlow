import { Component } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './context/AuthContext'
import { ToastProvider } from './context/ToastContext'
import { ProtectedRoute, RoleGuard } from './components/RouteGuards'
import AppLayout from './layouts/AppLayout'
import AboutPage from './pages/AboutPage'
import AuthPage from './pages/AuthPage'
import CatalogPage from './pages/CatalogPage'
import DashboardPage from './pages/DashboardPage'
import ErrorPage from './pages/ErrorPage'
import OrderDetailPage from './pages/OrderDetailPage'
import OrderFormPage from './pages/OrderFormPage'
import OrdersPage from './pages/OrdersPage'
import PeoplePage, { ClientDetailPage } from './pages/PeoplePage'
import ProfilePage from './pages/ProfilePage'
import StatisticsPage from './pages/StatisticsPage'
import './styles.css'

class ErrorBoundary extends Component {
  state = { failed: false }
  static getDerivedStateFromError() { return { failed: true } }
  render() {
    if (this.state.failed) return <main className="route-message">
      <h1>Не удалось отобразить страницу</h1>
      <button className="button button-primary" onClick={() => window.location.reload()}>Перезагрузить страницу</button>
    </main>
    return this.props.children
  }
}

createRoot(document.getElementById('root')).render(
  <ErrorBoundary><BrowserRouter future={{ v7_startTransition: true, v7_relativeSplatPath: true }}><ToastProvider><AuthProvider><Routes>
    <Route path="/login" element={<AuthPage key="login" />} />
    <Route path="/register" element={<AuthPage key="register" register />} />
    <Route path="/403" element={<ErrorPage forbidden />} />
    <Route path="/404" element={<ErrorPage />} />
    <Route element={<ProtectedRoute />}>
      <Route element={<AppLayout />}>
        <Route index element={<Navigate to="/dashboard" replace />} />
        <Route path="/dashboard" element={<DashboardPage />} />
        <Route path="/services" element={<CatalogPage />} />
        <Route path="/orders" element={<OrdersPage />} />
        <Route path="/orders/new" element={<OrderFormPage />} />
        <Route path="/orders/:id" element={<OrderDetailPage />} />
        <Route path="/profile" element={<ProfilePage />} />
        <Route path="/about" element={<AboutPage />} />
        <Route element={<RoleGuard roles={['EMPLOYEE', 'ADMIN']} />}>
          <Route path="/orders/:id/edit" element={<OrderFormPage edit />} />
          <Route path="/clients" element={<PeoplePage />} />
          <Route path="/clients/:id" element={<ClientDetailPage />} />
          <Route path="/statistics" element={<StatisticsPage />} />
        </Route>
        <Route element={<RoleGuard roles={['ADMIN']} />}>
          <Route path="/categories" element={<CatalogPage categories />} />
          <Route path="/users" element={<PeoplePage users />} />
        </Route>
      </Route>
    </Route>
    <Route path="*" element={<Navigate to="/404" replace />} />
  </Routes></AuthProvider></ToastProvider></BrowserRouter></ErrorBoundary>,
)
