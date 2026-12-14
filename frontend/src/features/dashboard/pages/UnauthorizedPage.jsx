import { Link } from 'react-router-dom';
import { ShieldAlert } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { getDashboardPathForRole } from '@/context/authState';
import { useAuth } from '@/hooks/useAuth';

export function UnauthorizedPage() {
  const { user, isAuthenticated } = useAuth();
  const homePath = isAuthenticated ? getDashboardPathForRole(user?.role) : '/login';

  return (
    <div className="flex min-h-screen flex-col items-center justify-center bg-slate-50 px-4 text-center">
      <div className="mb-4 flex h-12 w-12 items-center justify-center rounded-xl bg-amber-50 text-amber-700">
        <ShieldAlert className="h-6 w-6" aria-hidden="true" />
      </div>
      <h1 className="text-2xl font-semibold text-slate-900">Access restricted</h1>
      <p className="mt-2 max-w-md text-sm text-slate-600">
        Your current account role does not have access to this view.
      </p>
      <Link to={homePath} className="mt-6">
        <Button>Return to dashboard</Button>
      </Link>
    </div>
  );
}
