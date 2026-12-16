import { useEffect } from 'react';
import { AlertTriangle, Loader2, UserCheck, X } from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Button } from '@/components/ui/Button';
import { UserStatusBadge } from '@/features/users/components/UserStatusBadge';

export function UserStatusDialog({
  user,
  isSubmitting,
  errorMessage,
  onConfirm,
  onClose,
}) {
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

  const nextEnabled = !user.enabled;
  const isDisabling = !nextEnabled;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="user-status-dialog-title"
    >
      <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white shadow-xl">
        <div className="flex items-start justify-between border-b border-slate-100 px-6 py-4">
          <div className="flex items-center gap-2.5">
            <div
              className={
                isDisabling
                  ? 'flex h-9 w-9 items-center justify-center rounded-lg bg-amber-50 text-amber-700'
                  : 'flex h-9 w-9 items-center justify-center rounded-lg bg-emerald-50 text-emerald-700'
              }
            >
              {isDisabling ? (
                <AlertTriangle className="h-5 w-5" aria-hidden="true" />
              ) : (
                <UserCheck className="h-5 w-5" aria-hidden="true" />
              )}
            </div>
            <div>
              <h2 id="user-status-dialog-title" className="text-base font-semibold text-slate-900">
                {isDisabling ? 'Disable User Account' : 'Enable User Account'}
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
            aria-label="Close status dialog"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="space-y-4 px-6 py-5">
          <div className="flex items-center justify-between rounded-lg border border-slate-200 bg-slate-50 px-4 py-3 text-sm">
            <span className="text-slate-500">Current account status</span>
            <UserStatusBadge enabled={user.enabled} />
          </div>

          {isDisabling ? (
            <Alert variant="info" title="Effects of disabling this account">
              <ul className="mt-1 list-disc space-y-1 pl-4 text-xs">
                <li>The user will no longer be able to log in.</li>
                <li>Existing JWTs become invalid on subsequent protected API requests.</li>
                <li>Historical bookings remain intact.</li>
              </ul>
            </Alert>
          ) : (
            <Alert variant="info">
              Enabling this account allows the user to sign in and access LabSlot again.
            </Alert>
          )}

          {errorMessage && (
            <Alert variant="error" title="Status update failed">
              {errorMessage}
            </Alert>
          )}
        </div>

        <div className="flex items-center justify-end gap-3 border-t border-slate-100 px-6 py-4">
          <Button variant="secondary" onClick={onClose} disabled={isSubmitting}>
            Cancel
          </Button>
          <Button
            onClick={() => onConfirm(nextEnabled)}
            disabled={isSubmitting}
            className={
              isDisabling
                ? 'bg-red-600 hover:bg-red-700 focus-visible:ring-red-500 disabled:bg-red-400'
                : ''
            }
          >
            {isSubmitting ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                Updating...
              </>
            ) : isDisabling ? (
              'Confirm Disable Account'
            ) : (
              'Confirm Enable Account'
            )}
          </Button>
        </div>
      </div>
    </div>
  );
}
