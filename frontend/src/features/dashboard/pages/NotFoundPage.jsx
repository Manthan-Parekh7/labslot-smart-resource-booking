import { Link } from 'react-router-dom';
import { Button } from '@/components/ui/Button';
import { getDashboardPathForRole } from '@/context/authState';
import { useAuth } from '@/hooks/useAuth';

export function NotFoundPage() {
  const { user, isAuthenticated } = useAuth();
  const target = isAuthenticated ? getDashboardPathForRole(user?.role) : '/login';

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-slate-50 px-4 text-center">
      <p className="text-sm font-semibold text-indigo-600">404</p>
      <h1 className="mt-2 text-2xl font-semibold text-slate-900">Page not found</h1>
      <p className="mt-2 max-w-md text-sm text-slate-600">
        The requested LabSlot page does not exist.
      </p>
      <Link to={target} className="mt-6">
        <Button>{isAuthenticated ? 'Go to dashboard' : 'Go to sign in'}</Button>
      </Link>
    </div>
  );
}
