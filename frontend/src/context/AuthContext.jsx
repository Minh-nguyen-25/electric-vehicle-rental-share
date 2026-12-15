import React, { createContext, useContext, useState, useEffect } from 'react';
import { getProfileApi, clearTokens, logoutApi } from '../services/api';

const AuthContext = createContext(null);

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};

export const AuthProvider = ({ children }) => {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [isAuthModalOpen, setIsAuthModalOpen] = useState(false);

  useEffect(() => {
    // Check if token exists on mount
    const token = localStorage.getItem('evrent_token');
    if (token) {
      // Fetch user profile
      getProfileApi()
        .then((res) => {
          if (res?.data) {
            setUser(res.data);
          }
        })
        .catch(() => {
          // Token might be expired or invalid
          clearTokens();
        })
        .finally(() => {
          setLoading(false);
        });
    } else {
      setLoading(false);
    }
  }, []);

  const login = (token, userData) => {
    localStorage.setItem('evrent_token', token);
    setUser(userData);
    setIsAuthModalOpen(false);
  };

  const logout = () => {
    logoutApi();
    setUser(null);
  };

  // apiCall phát sự kiện này khi refresh token cũng hết hạn/bị thu hồi
  useEffect(() => {
    const onExpired = () => setUser(null);
    window.addEventListener('evrent-session-expired', onExpired);
    return () => window.removeEventListener('evrent-session-expired', onExpired);
  }, []);

  const updateUser = (userData) => {
    setUser(userData);
  };

  const openAuthModal = () => setIsAuthModalOpen(true);
  const closeAuthModal = () => setIsAuthModalOpen(false);

  return (
    <AuthContext.Provider value={{ user, loading, login, logout, updateUser, isAuthModalOpen, openAuthModal, closeAuthModal }}>
      {children}
    </AuthContext.Provider>
  );
};
