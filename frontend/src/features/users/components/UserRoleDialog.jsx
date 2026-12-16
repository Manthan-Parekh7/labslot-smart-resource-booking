import { useEffect, useState } from 'react';
import { Loader2, Shield, X } from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Button } from '@/components/ui/Button';
import { Label } from '@/components/ui/Input';
import { UserRoleBadge } from '@/features/users/components/UserRoleBadge';

const ROLE_OPTIONS = ['STUDENT', 'FACULTY', 'ADMIN'];

export function UserRoleDialog({
  user,
  isSubmitting,
  errorMessage,
  onConfirm,
  onClose,
}) {
  const [selectedRole, setSelectedRole] = useState('STUDENT');

  useEffect(() => {
    if (user) {
      setSelectedRole(user.role);
    }
  }, [user]);

  useEffect(() => {
    if (!user) {
      return undefined;
    }
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isSubmitting) {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [user, isSubmitting, onClose]);

  if (!user) {
    return null;
  }

  const unchanged = selectedRole === user.role;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="user-role-dialog-title"
    >
      <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white shadow-xl">
        <div className="flex items-start justify-between border-b border-slate-100 px-6 py-4">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
              <Shield className="h-5 w-5" aria-hidden="true" />
            </div>
            <div>
              <h2 id="user-role-dialog-title" className="text-base font-semibold text-slate-900">
                Change User Role
              </h2>
              <p className="text-xs text-slate-500">
                {user.name} ({user.email})
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={isSubmitting}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600 disabled:cursor-not-allowed disabled:opacity-50"
            aria-label="Close role dialog"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="space-y-4 px-6 py-5">
          <div className="flex items-center justify-between rounded-lg border border-slate-200 bg-slate-50 px-4 py-3 text-sm">
            <span className="text-slate-500">Current role</span>
            <UserRoleBadge role={user.role} />
          </div>

          <div>
            <Label htmlFor="target-user-role">New role</Label>
            <select
              id="target-user-role"
              value={selectedRole}
              onChange={(e) => setSelectedRole(e.target.value)}
              disabled={isSubmitting}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:cursor-not-allowed disabled:bg-slate-50"
            >
              {ROLE_OPTIONS.map((role) => (
                <option key={role} value={role}>
                  {role}
                </option>
              ))}
            </select>
          </div>

          <Alert variant="info">
            Changing a user&apos;s role invalidates their existing JWTs on subsequent requests; they will need to sign in again to receive their updated permissions.
          </Alert>

          {errorMessage && (
            <Alert variant="error" title="Role update failed">
              {errorMessage}
            </Alert>
          )}
        </div>

        <div className="flex items-center justify-end gap-3 border-t border-slate-100 px-6 py-4">
          <Button variant="secondary" onClick={onClose} disabled={isSubmitting}>
            Cancel
          </Button>
          <Button
            onClick={() => onConfirm(selectedRole)}
            disabled={isSubmitting || unchanged}
          >
            {isSubmitting ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                Updating...
              </>
            ) : (
              'Confirm Role Change'
            )}
          </Button>
        </div>
      </div>
    </div>
  );
}
