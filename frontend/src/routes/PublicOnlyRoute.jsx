import { Navigate, Outlet } from 'react-router-dom';
import { getDashboardPathForRole } from '@/context/authState';
import { useAuth } from '@/hooks/useAuth';

export function PublicOnlyRoute() {
  const { isAuthenticated, user } = useAuth();

  if (isAuthenticated) {
    return <Navigate to={getDashboardPathForRole(user?.role)} replace />;
  }

  return <Outlet />;
}
