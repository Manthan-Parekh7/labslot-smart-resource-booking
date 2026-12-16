import { useEffect, useState } from 'react';
import { Loader2, RefreshCw, X } from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Button } from '@/components/ui/Button';
import { Label } from '@/components/ui/Input';
import { ResourceStatusBadge } from '@/features/resources/components/ResourceStatusBadge';

const STATUS_OPTIONS = ['ACTIVE', 'MAINTENANCE', 'INACTIVE'];

function getStatusImpactDescription(status) {
  switch (status) {
    case 'ACTIVE':
      return 'ACTIVE resources are visible to students and faculty and can accept new bookings.';
    case 'MAINTENANCE':
      return 'MAINTENANCE resources are hidden from non-admins and cannot receive new bookings. Existing confirmed bookings remain intact.';
    case 'INACTIVE':
      return 'INACTIVE resources are hidden from non-admins and cannot receive new bookings. Existing confirmed bookings remain intact.';
    default:
      return '';
  }
}

export function ResourceStatusDialog({
  resource,
  isSubmitting,
  errorMessage,
  onConfirm,
  onClose,
}) {
  const [selectedStatus, setSelectedStatus] = useState('ACTIVE');

  useEffect(() => {
    if (resource) {
      setSelectedStatus(resource.status);
    }
  }, [resource]);

  useEffect(() => {
    if (!resource) {
      return undefined;
    }
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isSubmitting) {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [resource, isSubmitting, onClose]);

  if (!resource) {
    return null;
  }

  const unchanged = selectedStatus === resource.status;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="resource-status-title"
    >
      <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white shadow-xl">
        <div className="flex items-start justify-between border-b border-slate-100 px-6 py-4">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
              <RefreshCw className="h-5 w-5" aria-hidden="true" />
            </div>
            <div>
              <h2 id="resource-status-title" className="text-base font-semibold text-slate-900">
                Change Resource Status
              </h2>
              <p className="text-xs text-slate-500">{resource.name}</p>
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
            <span className="text-slate-500">Current status</span>
            <ResourceStatusBadge status={resource.status} />
          </div>

          <div>
            <Label htmlFor="new-resource-status">New status</Label>
            <select
              id="new-resource-status"
              value={selectedStatus}
              onChange={(e) => setSelectedStatus(e.target.value)}
              disabled={isSubmitting}
              className="mt-1.5 block w-full rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-indigo-500 focus:ring-2 focus:ring-indigo-100 focus:outline-none disabled:cursor-not-allowed disabled:bg-slate-50"
            >
              {STATUS_OPTIONS.map((opt) => (
                <option key={opt} value={opt}>
                  {opt}
                </option>
              ))}
            </select>
          </div>

          <Alert variant="info">{getStatusImpactDescription(selectedStatus)}</Alert>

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
            onClick={() => onConfirm(selectedStatus)}
            disabled={isSubmitting || unchanged}
          >
            {isSubmitting ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                Updating...
              </>
            ) : (
              'Confirm Status Change'
            )}
          </Button>
        </div>
      </div>
    </div>
  );
}
