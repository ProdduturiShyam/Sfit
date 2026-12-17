import React from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { Sparkles, Shirt, Layers, LogOut } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { getAdminAuthToken, setAdminAuthToken } from '../api';

export default function Navbar() {
  const location = useLocation();
  const navigate = useNavigate();
  const { user, quota, refreshQuota, logout } = useAuth();
  const [now, setNow] = React.useState(Date.now());
  const isCatalog = location.pathname === '/';
  const isAdmin = location.pathname.startsWith('/admin');
  const isStudio =
    location.pathname.startsWith('/capture') ||
    location.pathname.startsWith('/fitting') ||
    location.pathname.startsWith('/result');

  React.useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 1000);
    return () => window.clearInterval(timer);
  }, []);

  React.useEffect(() => {
    if (!quota?.cooldownUntil) return undefined;
    const delay = Math.max(0, new Date(quota.cooldownUntil).getTime() - Date.now()) + 100;
    const timer = window.setTimeout(() => {
      refreshQuota().catch((error) => console.error('Unable to refresh generation quota:', error));
    }, delay);
    return () => window.clearTimeout(timer);
  }, [quota?.cooldownUntil, refreshQuota]);

  const cooldownSeconds = quota?.cooldownUntil
    ? Math.max(0, Math.ceil((new Date(quota.cooldownUntil).getTime() - now) / 1000))
    : 0;
  const quotaLabel = cooldownSeconds > 0
    ? `Reset in ${Math.floor(cooldownSeconds / 60)}:${String(cooldownSeconds % 60).padStart(2, '0')}`
    : `${quota?.remaining ?? 3} try-ons left`;
  const hasSession = Boolean(user) || Boolean(getAdminAuthToken());

  const handleLogout = () => {
    setAdminAuthToken(null);
    logout();
    navigate(isAdmin ? '/admin/login' : '/login', { replace: true });
  };

  return (
    <header className="sticky top-0 z-50 border-b border-[#E8E2D5] bg-[#FAF8F5]/95 backdrop-blur-md transition-all">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 h-20 flex items-center justify-between gap-3">
        {/* Brand Logo: SFit – AI Virtual Try-On for Clothes */}
        <Link to="/" className="flex items-center gap-3 group">
          <div className="w-10 h-10 rounded-full bg-[#1A1817] flex items-center justify-center shadow-md group-hover:scale-105 transition-transform duration-300">
            <Sparkles className="w-5 h-5 text-[#C59B27]" aria-hidden="true" />
          </div>
          <div>
            <span className="font-serif text-2xl sm:text-3xl font-bold tracking-tight text-[#1A1817] block leading-none">
              SFit
            </span>
            <p className="text-[9px] text-[#6E675F] font-medium tracking-widest uppercase hidden sm:block mt-1">
              AI Virtual Try-On for Clothes
            </p>
          </div>
        </Link>

        {/* Primary Navigation Links */}
        <nav
          aria-label="Main navigation"
          className="hidden md:flex items-center gap-2 bg-[#F4EFE6] p-1.5 rounded-full border border-[#E8E2D5]"
        >
          <Link
            to="/"
            aria-current={isCatalog ? 'page' : undefined}
            className={`flex items-center gap-2 px-5 py-2 rounded-full text-xs font-bold transition-all duration-200 ${
              isCatalog
                ? 'bg-[#1A1817] text-white shadow-md'
                : 'text-[#57524A] hover:text-[#1A1817] hover:bg-white/60'
            }`}
          >
            <Shirt className="w-3.5 h-3.5" aria-hidden="true" /> Garment Catalog
          </Link>

          {!isAdmin && (
            <Link
              to="/capture"
              aria-current={isStudio ? 'page' : undefined}
              className={`flex items-center gap-2 px-5 py-2 rounded-full text-xs font-bold transition-all duration-200 ${
                isStudio
                  ? 'bg-[#1A1817] text-white shadow-md'
                  : 'text-[#57524A] hover:text-[#1A1817] hover:bg-white/60'
              }`}
            >
              <Layers className="w-3.5 h-3.5" aria-hidden="true" /> Try-On Studio
            </Link>
          )}
        </nav>

        {!isAdmin && user?.role === 'USER' && (
          <div
            className="shrink-0 rounded-full border border-[#E8E2D5] bg-white px-3 py-2 text-[10px] font-bold text-[#6E5228] sm:px-4 sm:text-xs"
            aria-live="polite"
            aria-label={`Generation quota: ${quotaLabel}`}
          >
            {quotaLabel}
          </div>
        )}

        {hasSession && (
          <button
            type="button"
            onClick={handleLogout}
            className="shrink-0 inline-flex items-center gap-2 rounded-full border border-[#D8D1C5] bg-white px-3 py-2 text-xs font-bold text-[#1A1817] transition-colors hover:bg-[#FFF5F2] hover:text-[#7A2E1A] sm:px-4"
          >
            <LogOut className="h-4 w-4" aria-hidden="true" />
            <span className="hidden sm:inline">Log out</span>
          </button>
        )}

      </div>

      {/* Mobile Navigation Bar */}
      {!isAdmin && (
        <nav
          aria-label="Mobile navigation"
          className="flex md:hidden items-center justify-around border-t border-[#E8E2D5] bg-[#FAF7F2] px-2 py-1.5 text-[11px] font-bold"
        >
          <Link to="/" aria-current={isCatalog ? 'page' : undefined} className="px-3 py-1.5 rounded-full text-[#1A1817]">
            Catalog
          </Link>
          <Link to="/capture" aria-current={isStudio ? 'page' : undefined} className="px-3 py-1.5 rounded-full text-[#1A1817]">
            Studio
          </Link>
        </nav>
      )}
    </header>
  );
}
