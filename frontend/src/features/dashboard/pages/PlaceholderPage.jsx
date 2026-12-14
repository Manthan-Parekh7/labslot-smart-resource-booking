import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { useAuth } from '@/hooks/useAuth';

export function PlaceholderPage({ title, description, showAccountDetails = false }) {
  const { user } = useAuth();

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight text-slate-900">{title}</h1>
        <p className="mt-1 text-sm text-slate-600">{description}</p>
      </div>

      <Card>
        <CardHeader>
          <CardTitle className="text-base">{title}</CardTitle>
          <CardDescription>
            {showAccountDetails
              ? 'Current authenticated session details.'
              : 'This section is scaffolded as part of the LabSlot frontend foundation.'}
          </CardDescription>
        </CardHeader>
        <CardContent>
          {showAccountDetails ? (
            <dl className="grid gap-4 sm:grid-cols-2">
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Name</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{user?.name}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Email</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{user?.email}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Role</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{user?.role}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">User ID</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{user?.id}</dd>
              </div>
            </dl>
          ) : (
            <div className="rounded-lg border border-dashed border-slate-200 bg-slate-50 p-6 text-center text-sm text-slate-500">
              Placeholder view — workflow integration will be added in upcoming milestones.
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
