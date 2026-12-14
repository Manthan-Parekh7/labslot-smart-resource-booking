import { createContext } from 'react';

export const AuthContext = createContext(null);

export function getDashboardPathForRole(role) {
  switch (role) {
    case 'ADMIN':
      return '/admin/dashboard';
    case 'FACULTY':
      return '/faculty/dashboard';
    case 'STUDENT':
    default:
      return '/student/dashboard';
  }
}
