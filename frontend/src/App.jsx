import React from 'react';
import { BrowserRouter, Routes, Route, Navigate, useNavigate } from 'react-router-dom';
import Hero from "./components/Hero";
import AdminDashboard from "./components/AdminDashboard";
import Navbar from './components/Navbar';
import ShareApp from './components/EVShare/ShareApp';
import LandingSplitScreen from './components/LandingSplitScreen';
import { AuthProvider, useAuth } from './context/AuthContext';
import { GoogleOAuthProvider } from '@react-oauth/google';

function RentApp() {
  const { user } = useAuth();
  const isAdmin = user && user.role === 'ADMIN';

  if (isAdmin) {
    return (
      <div className="min-h-screen flex flex-col font-sans relative overflow-hidden">
        <Navbar />
        <main className="flex-1 w-full z-10">
          <AdminDashboard />
        </main>
      </div>
    );
  }

  return (
    <div className="min-h-screen flex flex-col font-sans relative overflow-hidden">
      <Navbar />
      <main className="flex-1 w-full z-10">
        <Hero />
      </main>
      <footer className="relative z-10 border-t border-slate-200 py-6 mt-auto">
        <div className="max-w-7xl mx-auto px-6 flex flex-col sm:flex-row items-center justify-between text-xs text-gray-500">
          <div className="tracking-widest uppercase font-medium">
            EV RENT VIETNAM © 2026
          </div>
          <div className="flex space-x-6 mt-4 sm:mt-0">
            <a href="#" className="hover:text-slate-900 transition-colors">Terms</a>
            <a href="#" className="hover:text-slate-900 transition-colors">Privacy</a>
          </div>
        </div>
      </footer>
    </div>
  );
}



function LandingRoute() {
  const navigate = useNavigate();
  return (
    <LandingSplitScreen 
      onSelectMode={(mode) => {
        if (mode === 'RENT') navigate('/rent');
        if (mode === 'SHARE') navigate('/share');
      }} 
    />
  );
}

function AppRouter() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<LandingRoute />} />
        <Route path="/rent/*" element={<RentApp />} />
        <Route path="/share/*" element={<ShareApp />} />
        <Route path="*" element={<Navigate to="/" />} />
      </Routes>
    </BrowserRouter>
  );
}

export default function App() {
  const googleClientId = import.meta.env.VITE_GOOGLE_CLIENT_ID || '';

  return (
    <GoogleOAuthProvider clientId={googleClientId}>
      <AuthProvider>
        <AppRouter />
      </AuthProvider>
    </GoogleOAuthProvider>
  );
}
