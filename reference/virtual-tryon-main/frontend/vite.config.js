// FILE: frontend/vite.config.js
import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const proxyConfig = {
  '/api': {
    target: 'http://localhost:5000',
    changeOrigin: true,
    secure: false
  },
  '/uploads': {
    target: 'http://localhost:5000',
    changeOrigin: true,
    secure: false
  }
};

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: proxyConfig
  },
  preview: {
    port: 5173,
    proxy: proxyConfig
  }
});
