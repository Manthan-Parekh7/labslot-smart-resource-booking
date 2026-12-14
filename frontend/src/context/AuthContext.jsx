import { useCallback, useEffect, useMemo, useState } from 'react';
import { AuthContext } from '@/context/authState';
import { loginUser } from '@/features/auth/services/authService';
import { decodeJwtPayload, isTokenExpired } from '@/lib/jwt';
import {
  ACCESS_TOKEN_STORAGE_KEY,
  USER_STORAGE_KEY,
  registerUnauthorizedHandler,
} from '@/services/apiClient';

function readStoredSession() {
  const token = sessionStorage.getItem(ACCESS_TOKEN_STORAGE_KEY);
  const rawUser = sessionStorage.getItem(USER_STORAGE_KEY);

  if (!token || !rawUser || isTokenExpired(token)) {
    sessionStorage.removeItem(ACCESS_TOKEN_STORAGE_KEY);
    sessionStorage.removeItem(USER_STORAGE_KEY);
    return { token: null, user: null };
  }

  try {
    const user = JSON.parse(rawUser);
    const claims = decodeJwtPayload(token);
    if (!user?.id || !user?.role || !claims?.sub) {
      throw new Error('Incomplete session payload');
    }
    return { token, user };
  } catch {
    sessionStorage.removeItem(ACCESS_TOKEN_STORAGE_KEY);
    sessionStorage.removeItem(USER_STORAGE_KEY);
    return { token: null, user: null };
  }
}

export function AuthProvider({ children }) {
  const [session, setSession] = useState(() => readStoredSession());

  const logout = useCallback(() => {
    sessionStorage.removeItem(ACCESS_TOKEN_STORAGE_KEY);
    sessionStorage.removeItem(USER_STORAGE_KEY);
    setSession({ token: null, user: null });
  }, []);

  useEffect(() => {
    registerUnauthorizedHandler(logout);
    return () => registerUnauthorizedHandler(null);
  }, [logout]);

  const login = useCallback(async ({ email, password }) => {
    const data = await loginUser({ email, password });
    sessionStorage.setItem(ACCESS_TOKEN_STORAGE_KEY, data.accessToken);
    sessionStorage.setItem(USER_STORAGE_KEY, JSON.stringify(data.user));
    setSession({ token: data.accessToken, user: data.user });
    return data.user;
  }, []);

  const value = useMemo(
    () => ({
      token: session.token,
      user: session.user,
      isAuthenticated: Boolean(session.token && session.user),
      login,
      logout,
    }),
    [session, login, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
