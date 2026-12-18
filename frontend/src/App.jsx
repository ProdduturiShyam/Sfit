import React, { Suspense, lazy, useEffect, useRef } from 'react';
import { BrowserRouter as Router, Routes, Route, Navigate, useLocation } from 'react-router-dom';
import Navbar from './components/Navbar';
import Catalog from './pages/Catalog';
import ChatbotWidget from './components/ChatbotWidget';
import { TryOnProvider, useTryOn } from './context/TryOnContext';
import { ChatProvider } from './context/ChatContext';
import { AuthProvider, useAuth } from './context/AuthContext';

const BodyCapture = lazy(() => import('./pages/BodyCapture'));
const FittingProcess = lazy(() => import('./pages/FittingProcess'));
const FitResult = lazy(() => import('./pages/FitResult'));
const Login = lazy(() => import('./pages/Login'));
const AdminDashboard = lazy(() => import('./pages/AdminDashboard'));
const AdminLogin = lazy(() => import('./pages/AdminLogin'));
const AdminSettings = lazy(() => import('./pages/AdminSettings'));

function RouteLoader() {
  return (
    <div className="max-w-4xl mx-auto px-4 py-16 text-center" role="status" aria-live="polite">
      <p className="text-sm font-semibold text-[#6E675F]">Loading page...</p>
    </div>
  );
}

function AppShell() {
  const location = useLocation();
  const { user, token, isLoading } = useAuth();
  const { clearTryOnData } = useTryOn();
  const previousToken = useRef(token);
  const previousPath = useRef(location.pathname);

  useEffect(() => {
    if (previousToken.current !== token) clearTryOnData();
    previousToken.current = token;
  }, [token, clearTryOnData]);

  useEffect(() => {
    const previousPathname = previousPath.current;
    const pathContinuesCaptureFlow = ['/capture', '/fitting', '/result'].includes(location.pathname);
    if (previousPathname === '/result' && location.pathname !== '/result') {
      clearTryOnData();
    } else if (
      ['/capture', '/fitting'].includes(previousPathname)
      && !pathContinuesCaptureFlow
    ) {
      clearTryOnData();
    }
    previousPath.current = location.pathname;
  }, [location.pathname, clearTryOnData]);

  const isAdminPage = location.pathname.startsWith('/admin');
  const isDashboardPage = location.pathname === '/admin/dashboard';
  const isAdminSettingsPage = location.pathname === '/admin';
  const isLoginPage = location.pathname === '/login';
  const isTryOnFlow = ['/', '/capture', '/fitting', '/result'].includes(location.pathname);
  const showAppChrome = !isLoginPage && !isDashboardPage;

  if ((!isAdminPage || isDashboardPage) && isLoading) return <RouteLoader />;
  if ((!isAdminPage || isDashboardPage) && !isLoginPage && !user) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }
  const isAdminUser = user?.role === 'ADMIN' || user?.role === 'CO_ADMIN';
  if (isDashboardPage && !isAdminUser) return <Navigate to="/" replace />;
  if (isAdminSettingsPage && user && !isAdminUser) return <Navigate to="/" replace />;
  if (isLoginPage && user) return <Navigate to={isAdminUser ? '/admin/dashboard' : '/'} replace />;
  if (!isAdminPage && !isTryOnFlow && isAdminUser) return <Navigate to="/admin/dashboard" replace />;
  if (isAdminPage && !isDashboardPage && !isAdminSettingsPage && !isLoading && isAdminUser) {
    return <Navigate to="/admin/dashboard" replace />;
  }

  return (
    <div className="min-h-screen flex flex-col bg-[#FAF8F5] text-[#1A1817] selection:bg-[#8C6D3F] selection:text-white">
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:fixed focus:top-3 focus:left-3 focus:z-[100] focus:px-4 focus:py-2 focus:rounded-full focus:bg-[#1A1817] focus:text-white focus:text-xs focus:font-bold focus:shadow-lg"
      >
        Skip to main content
      </a>

      {showAppChrome && <Navbar />}

      <main id="main-content" tabIndex={-1} className="flex-1 outline-none">
        <Suspense fallback={<RouteLoader />}>
          <Routes>
            <Route path="/login" element={<Login />} />
            <Route path="/" element={<Catalog />} />
            <Route path="/capture" element={<BodyCapture />} />
            <Route path="/fitting" element={<FittingProcess />} />
            <Route path="/result" element={<FitResult />} />
            <Route path="/admin/login" element={<AdminLogin />} />
            <Route path="/admin/dashboard" element={<AdminDashboard />} />
            <Route path="/admin" element={<AdminSettings />} />
            <Route path="*" element={<Navigate to="/" replace />} />
          </Routes>
        </Suspense>
      </main>

      {/* Global AI Assistant Floating Chatbot Widget */}
      {showAppChrome && <ChatbotWidget />}

      {!isLoginPage && <footer className={`border-t border-[#E8E2D5] bg-[#FAF7F2] py-8 text-center text-xs text-[#6E675F] ${isAdminPage ? 'admin-page-footer' : ''}`}>
        <div className="max-w-7xl mx-auto px-4 flex flex-col sm:flex-row items-center justify-between gap-4">
          <div className="flex items-center gap-2 font-bold text-[#1A1817]">
            <span className="w-2 h-2 rounded-full bg-[#8C6D3F]" aria-hidden="true" />
            <span className="font-serif font-bold text-[#1A1817] text-sm">SFit</span> – AI Virtual Try-On for Clothes
          </div>
          <p>© {new Date().getFullYear()} SFit – AI Virtual Try-On for Clothes. All rights reserved.</p>
        </div>
      </footer>}
    </div>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <TryOnProvider>
        <ChatProvider>
          <Router>
            <AppShell />
          </Router>
        </ChatProvider>
      </TryOnProvider>
    </AuthProvider>
  );
}
