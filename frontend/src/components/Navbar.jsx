import React from 'react';
import { Link, useLocation } from 'react-router-dom';
import { Sparkles, Shirt, Layers, ShieldCheck } from 'lucide-react';

export default function Navbar() {
  const location = useLocation();

  const isCatalog = location.pathname === '/';
  const isStudio =
    location.pathname.startsWith('/capture') ||
    location.pathname.startsWith('/fitting') ||
    location.pathname.startsWith('/result');
  const isPremium = location.pathname.startsWith('/admin');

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
        </nav>

        <Link
          to="/admin/login"
          aria-current={isPremium ? 'page' : undefined}
          className="group inline-flex shrink-0 items-center gap-2 rounded-full border border-[#C59B27]/70 bg-gradient-to-br from-[#2D2A26] to-[#1A1817] px-3.5 py-2 text-xs font-extrabold text-[#F4D783] shadow-md shadow-[#8C6D3F]/20 ring-1 ring-[#C59B27]/20 transition-all duration-200 hover:-translate-y-0.5 hover:border-[#E3BB4B] hover:shadow-lg hover:shadow-[#8C6D3F]/30 focus-visible:outline-offset-4 sm:px-4"
        >
          <ShieldCheck className="h-4 w-4 text-[#C59B27] transition-transform group-hover:scale-110" aria-hidden="true" />
          <span>Premium</span>
          <Sparkles className="h-3 w-3 text-[#C59B27]" aria-hidden="true" />
        </Link>
      </div>

      {/* Mobile Navigation Bar */}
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
    </header>
  );
}
