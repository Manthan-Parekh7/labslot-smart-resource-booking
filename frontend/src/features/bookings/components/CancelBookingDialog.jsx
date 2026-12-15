import { useEffect } from 'react';
import { AlertTriangle, Loader2, X } from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Button } from '@/components/ui/Button';

function formatDateOnly(isoString) {
  const date = new Date(isoString);
  return Number.isNaN(date.getTime())
    ? isoString
    : date.toLocaleDateString(undefined, {
        weekday: 'short',
        year: 'numeric',
        month: 'short',
        day: 'numeric',
      });
}

function formatTimeOnly(isoString) {
  const date = new Date(isoString);
  return Number.isNaN(date.getTime())
    ? isoString
    : date.toLocaleTimeString(undefined, {
        hour: '2-digit',
        minute: '2-digit',
      });
}

export function CancelBookingDialog({
  booking,
  isSubmitting,
  errorMessage,
  onConfirm,
  onClose,
}) {
  useEffect(() => {
    if (!booking) {
      return undefined;
    }
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isSubmitting) {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [booking, isSubmitting, onClose]);

  if (!booking) {
    return null;
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/45 p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="cancel-booking-title"
    >
      <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white shadow-xl">
        <div className="flex items-start justify-between border-b border-slate-100 px-6 py-4">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-amber-50 text-amber-700">
              <AlertTriangle className="h-5 w-5" aria-hidden="true" />
            </div>
            <div>
              <h2
                id="cancel-booking-title"
                className="text-base font-semibold text-slate-900"
              >
                Cancel Booking #{booking.bookingId}
              </h2>
              <p className="text-xs text-slate-500">
                Review the reservation details before cancelling.
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={isSubmitting}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600 disabled:cursor-not-allowed disabled:opacity-50"
            aria-label="Close cancellation dialog"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <div className="space-y-4 px-6 py-5">
          <dl className="space-y-2.5 rounded-lg border border-slate-200 bg-slate-50 p-4 text-sm">
            <div className="flex items-center justify-between gap-2">
              <dt className="text-slate-500">Resource</dt>
              <dd className="font-medium text-slate-900">{booking.resourceName}</dd>
            </div>
            <div className="flex items-center justify-between gap-2">
              <dt className="text-slate-500">Date</dt>
              <dd className="font-medium text-slate-900">{formatDateOnly(booking.startTime)}</dd>
            </div>
            <div className="flex items-center justify-between gap-2">
              <dt className="text-slate-500">Start time</dt>
              <dd className="font-medium text-slate-900">{formatTimeOnly(booking.startTime)}</dd>
            </div>
            <div className="flex items-center justify-between gap-2">
              <dt className="text-slate-500">End time</dt>
              <dd className="font-medium text-slate-900">{formatTimeOnly(booking.endTime)}</dd>
            </div>
          </dl>

          <Alert variant="info">
            Cancelling this booking will immediately release the reserved time slot so other users can book it.
          </Alert>

          {errorMessage && (
            <Alert variant="error" title="Cancellation failed">
              {errorMessage}
            </Alert>
          )}
        </div>

        <div className="flex items-center justify-end gap-3 border-t border-slate-100 px-6 py-4">
          <Button variant="secondary" onClick={onClose} disabled={isSubmitting}>
            Keep Booking
          </Button>
          <Button
            onClick={onConfirm}
            disabled={isSubmitting}
            className="bg-red-600 hover:bg-red-700 focus-visible:ring-red-500 disabled:bg-red-400"
          >
            {isSubmitting ? (
              <>
                <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                Cancelling...
              </>
            ) : (
              'Confirm Cancellation'
            )}
          </Button>
        </div>
      </div>
    </div>
  );
}
