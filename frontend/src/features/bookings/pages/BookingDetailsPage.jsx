import { useEffect, useMemo, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import axios from 'axios';
import { ArrowLeft, Loader2 } from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { BookingStatusBadge } from '@/features/bookings/components/BookingStatusBadge';
import { CancelBookingDialog } from '@/features/bookings/components/CancelBookingDialog';
import { useFreshNow } from '@/features/bookings/hooks/useFreshNow';
import {
  cancelBooking,
  classifyCancellationError,
  getBookingById,
} from '@/features/bookings/services/bookingService';
import {
  formatLocalDateTime,
  formatLocalInterval,
  isBookingCancellable,
} from '@/features/resources/utils/availabilityTime';
import { extractApiError } from '@/services/apiClient';

export function BookingDetailsPage({
  backTo = '/bookings/me',
  backLabel = 'Back to My Bookings',
  showUserId = false,
  allowCancellation = true,
}) {
  const { id } = useParams();
  const [booking, setBooking] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorState, setErrorState] = useState(null);
  const [retryToken, setRetryToken] = useState(0);

  const [isCancelDialogOpen, setIsCancelDialogOpen] = useState(false);
  const [isCancelling, setIsCancelling] = useState(false);
  const [cancelError, setCancelError] = useState('');
  const [cancelSuccessMessage, setCancelSuccessMessage] = useState('');
  const [eligibilityNotice, setEligibilityNotice] = useState('');

  const targetTimestamps = useMemo(
    () => (booking?.status === 'CONFIRMED' ? [booking.startTime] : []),
    [booking]
  );
  const { nowMs, refreshNow } = useFreshNow(targetTimestamps);

  useEffect(() => {
    const controller = new AbortController();

    async function loadBooking() {
      setIsLoading(true);
      setErrorState(null);

      try {
        const data = await getBookingById(id, controller.signal);
        setBooking(data);
      } catch (error) {
        if (axios.isCancel(error) || error.name === 'CanceledError') {
          return;
        }
        const apiError = extractApiError(error);
        if (apiError.status === 404) {
          setErrorState({
            notFound: true,
            message: 'The requested booking could not be found.',
          });
        } else if (apiError.status === 403) {
          setErrorState({
            notFound: false,
            message: 'You do not have permission to view this booking.',
          });
        } else if (apiError.status >= 500) {
          setErrorState({
            notFound: false,
            message: 'The server encountered an error while loading this booking.',
          });
        } else {
          setErrorState({
            notFound: false,
            message: apiError.message,
          });
        }
      } finally {
        if (!controller.signal.aborted) {
          setIsLoading(false);
        }
      }
    }

    loadBooking();
    return () => controller.abort();
  }, [id, retryToken]);

  const handleRequestCancel = () => {
    const currentNow = refreshNow();
    setCancelSuccessMessage('');
    if (!isBookingCancellable(booking, currentNow)) {
      setEligibilityNotice(
        'This booking can no longer be cancelled because its scheduled start time has been reached.'
      );
      return;
    }
    setEligibilityNotice('');
    setCancelError('');
    setIsCancelDialogOpen(true);
  };

  const handleConfirmCancel = async () => {
    if (!booking || isCancelling) {
      return;
    }

    setIsCancelling(true);
    setCancelError('');

    try {
      const updated = await cancelBooking(booking.bookingId);
      setBooking(updated);
      setIsCancelDialogOpen(false);
      setCancelSuccessMessage(
        `Booking #${updated.bookingId} has been cancelled and the time slot was released.`
      );
    } catch (error) {
      const apiError = extractApiError(error);
      setCancelError(classifyCancellationError(apiError));
      if (apiError.status === 409) {
        setRetryToken((prev) => prev + 1);
      }
    } finally {
      setIsCancelling(false);
    }
  };

  const cancellable = allowCancellation && isBookingCancellable(booking, nowMs);

  return (
    <div className="space-y-6">
      <div>
        <Link
          to={backTo}
          className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-600 transition-colors hover:text-slate-900"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          {backLabel}
        </Link>
      </div>

      {cancelSuccessMessage && (
        <Alert variant="success" title="Booking cancelled">
          {cancelSuccessMessage}
        </Alert>
      )}

      {eligibilityNotice && (
        <Alert variant="info" title="Cancellation unavailable">
          {eligibilityNotice}
        </Alert>
      )}

      {isLoading ? (
        <Card>
          <CardContent className="flex items-center justify-center gap-3 py-14 text-sm text-slate-500">
            <Loader2 className="h-5 w-5 animate-spin text-indigo-600" aria-hidden="true" />
            <span>Loading booking details...</span>
          </CardContent>
        </Card>
      ) : errorState ? (
        <Card>
          <CardHeader>
            <CardTitle>
              {errorState.notFound ? 'Booking not found' : 'Unable to load booking'}
            </CardTitle>
            <CardDescription>{errorState.message}</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            {!errorState.notFound && <Alert variant="error">{errorState.message}</Alert>}
            <div className="flex flex-wrap gap-3">
              <Link to={backTo}>
                <Button variant="secondary">{backLabel}</Button>
              </Link>
              {!errorState.notFound && (
                <Button onClick={() => setRetryToken((prev) => prev + 1)}>
                  Try again
                </Button>
              )}
            </div>
          </CardContent>
        </Card>
      ) : booking ? (
        <Card>
          <CardHeader className="space-y-4">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
              <div className="space-y-2">
                <div className="flex flex-wrap items-center gap-2">
                  <BookingStatusBadge status={booking.status} />
                  <span className="text-xs font-medium text-slate-500">
                    Booking #{booking.bookingId}
                  </span>
                </div>
                <CardTitle className="text-2xl">{booking.resourceName}</CardTitle>
                <CardDescription>
                  Reserved interval (local time):{' '}
                  {formatLocalInterval(booking.startTime, booking.endTime)}
                </CardDescription>
              </div>

              <div className="flex flex-col items-start gap-1.5 sm:items-end">
                {allowCancellation && booking.status === 'CONFIRMED' && (
                  <>
                    <Button
                      variant="secondary"
                      disabled={!cancellable}
                      onClick={handleRequestCancel}
                      className={
                        cancellable
                          ? 'border-red-200 text-red-700 hover:bg-red-50'
                          : ''
                      }
                    >
                      Cancel Booking
                    </Button>
                    {!cancellable && (
                      <span className="text-xs text-slate-500">
                        Cannot be cancelled once start time is reached.
                      </span>
                    )}
                  </>
                )}
              </div>
            </div>
          </CardHeader>

          <CardContent className="space-y-6">
            <dl className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Booking ID</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">
                  #{booking.bookingId}
                </dd>
              </div>
              {showUserId && (
                <div>
                  <dt className="text-xs font-medium text-slate-500 uppercase">User ID</dt>
                  <dd className="mt-1 text-sm font-medium text-slate-900">
                    User #{booking.userId}
                  </dd>
                </div>
              )}
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Resource</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">
                  {booking.resourceName} (ID #{booking.resourceId})
                </dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Status</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{booking.status}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Start Time</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">
                  {formatLocalDateTime(booking.startTime)}
                </dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">End Time</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">
                  {formatLocalDateTime(booking.endTime)}
                </dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Created</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">
                  {formatLocalDateTime(booking.createdAt)}
                </dd>
              </div>
              {booking.cancelledAt && (
                <div>
                  <dt className="text-xs font-medium text-slate-500 uppercase">
                    Cancelled At
                  </dt>
                  <dd className="mt-1 text-sm font-medium text-slate-900">
                    {formatLocalDateTime(booking.cancelledAt)}
                  </dd>
                </div>
              )}
            </dl>

            <div className="flex flex-wrap gap-3 border-t border-slate-100 pt-4">
              <Link to={`/resources/${booking.resourceId}`}>
                <Button variant="secondary">View Resource</Button>
              </Link>
              <Link to={backTo}>
                <Button variant="secondary">{backLabel}</Button>
              </Link>
            </div>
          </CardContent>
        </Card>
      ) : null}

      <CancelBookingDialog
        booking={isCancelDialogOpen ? booking : null}
        isSubmitting={isCancelling}
        errorMessage={cancelError}
        onConfirm={handleConfirmCancel}
        onClose={() => {
          if (!isCancelling) {
            setIsCancelDialogOpen(false);
            setCancelError('');
          }
        }}
      />
    </div>
  );
}
