import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import axios from 'axios';
import {
  ArrowRight,
  CalendarX2,
  ChevronLeft,
  ChevronRight,
  Loader2,
} from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Button } from '@/components/ui/Button';
import { Card, CardContent } from '@/components/ui/Card';
import { BookingStatusBadge } from '@/features/bookings/components/BookingStatusBadge';
import { CancelBookingDialog } from '@/features/bookings/components/CancelBookingDialog';
import { useFreshNow } from '@/features/bookings/hooks/useFreshNow';
import {
  cancelBooking,
  classifyCancellationError,
  getMyBookings,
} from '@/features/bookings/services/bookingService';
import {
  formatLocalDateTime,
  formatLocalInterval,
  isBookingCancellable,
} from '@/features/resources/utils/availabilityTime';
import { extractApiError } from '@/services/apiClient';

const DEFAULT_PAGE_SIZE = 20;
const DEFAULT_SORT = 'createdAt,desc';

function formatLoadError(apiError) {
  if (apiError.status === 403) {
    return 'You do not have permission to view these bookings.';
  }
  if (apiError.status >= 500) {
    return 'The server encountered an error while loading your bookings. Please try again.';
  }
  return apiError.message;
}

export function MyBookingsPage() {
  const [page, setPage] = useState(0);
  const [pageData, setPageData] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState('');
  const [refreshToken, setRefreshToken] = useState(0);

  const [bookingToCancel, setBookingToCancel] = useState(null);
  const [isCancelling, setIsCancelling] = useState(false);
  const [cancelError, setCancelError] = useState('');
  const [cancelSuccessMessage, setCancelSuccessMessage] = useState('');
  const [eligibilityNotice, setEligibilityNotice] = useState('');

  const bookings = useMemo(() => pageData?.content || [], [pageData]);
  const confirmedStartTimes = useMemo(
    () =>
      bookings
        .filter((b) => b.status === 'CONFIRMED')
        .map((b) => b.startTime),
    [bookings]
  );
  const { nowMs, refreshNow } = useFreshNow(confirmedStartTimes);

  useEffect(() => {
    const controller = new AbortController();

    async function loadBookings() {
      setIsLoading(true);
      setErrorMessage('');

      try {
        const data = await getMyBookings(
          { page, size: DEFAULT_PAGE_SIZE, sort: DEFAULT_SORT },
          controller.signal
        );
        setPageData(data);
      } catch (error) {
        if (axios.isCancel(error) || error.name === 'CanceledError') {
          return;
        }
        const apiError = extractApiError(error);
        setErrorMessage(formatLoadError(apiError));
      } finally {
        if (!controller.signal.aborted) {
          setIsLoading(false);
        }
      }
    }

    loadBookings();
    return () => controller.abort();
  }, [page, refreshToken]);

  const handleRequestCancel = (booking) => {
    const currentNow = refreshNow();
    setCancelSuccessMessage('');
    if (!isBookingCancellable(booking, currentNow)) {
      setEligibilityNotice(
        `Booking #${booking.bookingId} can no longer be cancelled because its scheduled start time has been reached.`
      );
      return;
    }
    setEligibilityNotice('');
    setCancelError('');
    setBookingToCancel(booking);
  };

  const handleConfirmCancel = async () => {
    if (!bookingToCancel || isCancelling) {
      return;
    }

    setIsCancelling(true);
    setCancelError('');

    try {
      const updated = await cancelBooking(bookingToCancel.bookingId);
      setPageData((prev) => {
        if (!prev?.content) {
          return prev;
        }
        return {
          ...prev,
          content: prev.content.map((item) =>
            item.bookingId === updated.bookingId ? updated : item
          ),
        };
      });
      setCancelSuccessMessage(
        `Booking #${updated.bookingId} (${updated.resourceName}) has been cancelled.`
      );
      setBookingToCancel(null);
    } catch (error) {
      const apiError = extractApiError(error);
      setCancelError(classifyCancellationError(apiError));
      if (apiError.status === 409) {
        setRefreshToken((prev) => prev + 1);
      }
    } finally {
      setIsCancelling(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-2 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900">
            My Bookings
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            View your laboratory and equipment reservations and cancel upcoming bookings.
          </p>
        </div>
        {pageData && (
          <p className="text-sm font-medium text-slate-600">
            {pageData.totalElements}{' '}
            {pageData.totalElements === 1 ? 'booking' : 'bookings'} total
          </p>
        )}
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

      {errorMessage && (
        <Alert variant="error" title="Unable to load bookings">
          <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <span>{errorMessage}</span>
            <Button
              variant="secondary"
              size="sm"
              onClick={() => setRefreshToken((prev) => prev + 1)}
            >
              Try again
            </Button>
          </div>
        </Alert>
      )}

      {isLoading ? (
        <Card>
          <CardContent className="flex items-center justify-center gap-3 py-14 text-sm text-slate-500">
            <Loader2 className="h-5 w-5 animate-spin text-indigo-600" aria-hidden="true" />
            <span>Loading your bookings...</span>
          </CardContent>
        </Card>
      ) : !errorMessage && bookings.length === 0 ? (
        <Card>
          <CardContent className="flex flex-col items-center justify-center py-14 text-center">
            <div className="mb-3 flex h-11 w-11 items-center justify-center rounded-xl bg-slate-100 text-slate-500">
              <CalendarX2 className="h-5 w-5" aria-hidden="true" />
            </div>
            <h2 className="text-base font-semibold text-slate-900">No bookings yet</h2>
            <p className="mt-1 max-w-md text-sm text-slate-500">
              You have not reserved any resources yet. Browse active resources to check availability and book a slot.
            </p>
            <Link to="/resources" className="mt-4">
              <Button>Browse Resources</Button>
            </Link>
          </CardContent>
        </Card>
      ) : (
        <>
          {/* Desktop table */}
          <Card className="hidden overflow-hidden md:block">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50 text-xs font-medium text-slate-500 uppercase">
                  <tr>
                    <th className="px-5 py-3.5">Booking</th>
                    <th className="px-5 py-3.5">Resource</th>
                    <th className="px-5 py-3.5">Reserved Interval (Local)</th>
                    <th className="px-5 py-3.5">Status</th>
                    <th className="px-5 py-3.5">Created</th>
                    <th className="px-5 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {bookings.map((booking) => {
                    const cancellable = isBookingCancellable(booking, nowMs);
                    return (
                      <tr key={booking.bookingId} className="hover:bg-slate-50/70">
                        <td className="px-5 py-4 font-medium text-slate-900">
                          #{booking.bookingId}
                        </td>
                        <td className="px-5 py-4">
                          <div className="font-medium text-slate-900">
                            {booking.resourceName}
                          </div>
                          <div className="text-xs text-slate-500">
                            Resource #{booking.resourceId}
                          </div>
                        </td>
                        <td className="px-5 py-4 text-slate-700">
                          {formatLocalInterval(booking.startTime, booking.endTime)}
                        </td>
                        <td className="px-5 py-4">
                          <BookingStatusBadge status={booking.status} />
                        </td>
                        <td className="px-5 py-4 text-xs text-slate-500">
                          {formatLocalDateTime(booking.createdAt)}
                        </td>
                        <td className="px-5 py-4 text-right">
                          <div className="inline-flex items-center gap-2">
                            <Link to={`/bookings/${booking.bookingId}`}>
                              <Button variant="secondary" size="sm">
                                Details
                              </Button>
                            </Link>
                            {cancellable && (
                              <Button
                                variant="secondary"
                                size="sm"
                                className="border-red-200 text-red-700 hover:bg-red-50"
                                onClick={() => handleRequestCancel(booking)}
                              >
                                Cancel
                              </Button>
                            )}
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </Card>

          {/* Mobile cards */}
          <div className="space-y-3 md:hidden">
            {bookings.map((booking) => {
              const cancellable = isBookingCancellable(booking, nowMs);
              return (
                <Card key={booking.bookingId}>
                  <CardContent className="space-y-3 p-4">
                    <div className="flex items-start justify-between gap-2">
                      <div>
                        <p className="text-xs font-medium text-slate-500">
                          Booking #{booking.bookingId}
                        </p>
                        <h2 className="text-base font-semibold text-slate-900">
                          {booking.resourceName}
                        </h2>
                      </div>
                      <BookingStatusBadge status={booking.status} />
                    </div>

                    <div className="space-y-1 text-sm text-slate-600">
                      <p>{formatLocalInterval(booking.startTime, booking.endTime)}</p>
                      <p className="text-xs text-slate-500">
                        Created: {formatLocalDateTime(booking.createdAt)}
                      </p>
                    </div>

                    <div className="flex flex-wrap items-center gap-2 border-t border-slate-100 pt-3">
                      <Link to={`/bookings/${booking.bookingId}`}>
                        <Button variant="secondary" size="sm">
                          View Details
                          <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
                        </Button>
                      </Link>
                      {cancellable && (
                        <Button
                          variant="secondary"
                          size="sm"
                          className="border-red-200 text-red-700 hover:bg-red-50"
                          onClick={() => handleRequestCancel(booking)}
                        >
                          Cancel Booking
                        </Button>
                      )}
                    </div>
                  </CardContent>
                </Card>
              );
            })}
          </div>

          {pageData && pageData.totalPages > 1 && (
            <div className="flex flex-col gap-3 border-t border-slate-200 pt-4 sm:flex-row sm:items-center sm:justify-between">
              <p className="text-sm text-slate-600">
                Page {pageData.page + 1} of {pageData.totalPages}
              </p>
              <div className="flex items-center gap-2">
                <Button
                  variant="secondary"
                  size="sm"
                  disabled={pageData.first || isLoading}
                  onClick={() => setPage((prev) => Math.max(0, prev - 1))}
                >
                  <ChevronLeft className="h-4 w-4" aria-hidden="true" />
                  Previous
                </Button>
                <Button
                  variant="secondary"
                  size="sm"
                  disabled={pageData.last || isLoading}
                  onClick={() => setPage((prev) => prev + 1)}
                >
                  Next
                  <ChevronRight className="h-4 w-4" aria-hidden="true" />
                </Button>
              </div>
            </div>
          )}
        </>
      )}

      <CancelBookingDialog
        booking={bookingToCancel}
        isSubmitting={isCancelling}
        errorMessage={cancelError}
        onConfirm={handleConfirmCancel}
        onClose={() => {
          if (!isCancelling) {
            setBookingToCancel(null);
            setCancelError('');
          }
        }}
      />
    </div>
  );
}
