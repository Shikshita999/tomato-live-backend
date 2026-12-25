import React, { createContext, useContext, useEffect, useState } from 'react';
import { api } from '../api/client';
import { AuthResponse, Role, UserProfile } from '../types';

interface AuthState {
  token: string | null;
  username: string | null;
  role: Role | null;
  actorId: string | null;
  profile: UserProfile | null;
}

interface AuthContextValue extends AuthState {
  loading: boolean;
  login: (username: string, password: string) => Promise<AuthResponse>;
  register: (payload: {
    username: string;
    password: string;
    role: Role;
    name?: string;
    latitude?: number;
    longitude?: number;
    capacity?: number;
  }) => Promise<AuthResponse>;
  refreshProfile: () => Promise<void>;
  logout: () => void;
}

const STORAGE_KEY = 'tomato_live_auth';

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [state, setState] = useState<AuthState>(() => {
    try {
      const saved = localStorage.getItem(STORAGE_KEY);
      if (saved) {
        const parsed = JSON.parse(saved);
        return {
          token: parsed.token || null,
          username: parsed.username || null,
          role: parsed.role || null,
          actorId: parsed.actorId || null,
          profile: null,
        };
      }
    } catch {
      // ignore corrupted storage
    }
    return { token: null, username: null, role: null, actorId: null, profile: null };
  });

  const [loading, setLoading] = useState<boolean>(!!state.token);

  const persistSession = (res: AuthResponse) => {
    localStorage.setItem(
      STORAGE_KEY,
      JSON.stringify({
        token: res.token,
        username: res.username,
        role: res.role,
        actorId: res.actorId,
      })
    );
  };

  const logout = () => {
    localStorage.removeItem(STORAGE_KEY);
    setState({ token: null, username: null, role: null, actorId: null, profile: null });
  };

  const refreshProfile = async () => {
    if (!state.token) return;
    try {
      const profile = await api.getProfile(state.token);
      setState((prev) => ({ ...prev, profile }));
    } catch {
      logout();
    }
  };

  useEffect(() => {
    if (!state.token) {
      setLoading(false);
      return;
    }
    api
      .getProfile(state.token)
      .then((profile) => {
        setState((prev) => ({ ...prev, profile }));
      })
      .catch(() => {
        logout();
      })
      .finally(() => setLoading(false));
  }, [state.token]);

  const completeAuth = async (res: AuthResponse): Promise<AuthResponse> => {
    let profile: UserProfile | null = null;
    try {
      profile = await api.getProfile(res.token);
    } catch (err) {
      localStorage.removeItem(STORAGE_KEY);
      throw err;
    }
    persistSession(res);
    setState({
      token: res.token,
      username: res.username,
      role: res.role,
      actorId: res.actorId,
      profile,
    });
    return res;
  };

  const login = async (username: string, password: string) => {
    const res = await api.login(username, password);
    return completeAuth(res);
  };

  const register = async (payload: {
    username: string;
    password: string;
    role: Role;
    name?: string;
    latitude?: number;
    longitude?: number;
    capacity?: number;
  }) => {
    const res = await api.register(payload);
    return completeAuth(res);
  };

  return (
    <AuthContext.Provider
      value={{
        ...state,
        loading,
        login,
        register,
        refreshProfile,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
