import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import axios from 'axios';
import {
  ArrowRight,
  ChevronLeft,
  ChevronRight,
  ClipboardList,
  Loader2,
  SearchX,
} from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Button } from '@/components/ui/Button';
import { Card, CardContent } from '@/components/ui/Card';
import { AdminBookingFilters } from '@/features/bookings/components/AdminBookingFilters';
import { BookingStatusBadge } from '@/features/bookings/components/BookingStatusBadge';
import { getAllBookings } from '@/features/bookings/services/bookingService';
import {
  formatLocalDateTime,
  formatLocalInterval,
} from '@/features/resources/utils/availabilityTime';
import { extractApiError } from '@/services/apiClient';

const DEFAULT_PAGE_SIZE = 20;
const DEFAULT_SORT = 'createdAt,desc';

function formatLoadError(apiError) {
  if (apiError.status === 403) {
    return 'Administrator permission is required to view all bookings.';
  }
  if (apiError.status >= 500) {
    return 'The server encountered an error while loading bookings. Please try again.';
  }
  return apiError.message;
}

export function AdminBookingsPage() {
  const [page, setPage] = useState(0);
  const [pageData, setPageData] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState('');
  const [retryToken, setRetryToken] = useState(0);

  const [searchQuery, setSearchQuery] = useState('');
  const [selectedStatus, setSelectedStatus] = useState('ALL');

  useEffect(() => {
    const controller = new AbortController();

    async function loadBookings() {
      setIsLoading(true);
      setErrorMessage('');

      try {
        const data = await getAllBookings(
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
  }, [page, retryToken]);

  const bookingsOnPage = useMemo(() => pageData?.content || [], [pageData]);
  const hasActiveFilters = searchQuery.trim().length > 0 || selectedStatus !== 'ALL';

  const filteredBookings = useMemo(() => {
    const query = searchQuery.trim().toLowerCase();
    return bookingsOnPage.filter((booking) => {
      const matchesStatus =
        selectedStatus === 'ALL' || booking.status === selectedStatus;
      if (!matchesStatus) {
        return false;
      }
      if (!query) {
        return true;
      }
      const bookingIdStr = String(booking.bookingId ?? '');
      const userIdStr = String(booking.userId ?? '');
      const resourceName = (booking.resourceName || '').toLowerCase();
      return (
        bookingIdStr.includes(query) ||
        userIdStr.includes(query) ||
        resourceName.includes(query)
      );
    });
  }, [bookingsOnPage, searchQuery, selectedStatus]);

  const handleResetFilters = () => {
    setSearchQuery('');
    setSelectedStatus('ALL');
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-2 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900">
            All Bookings
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Read-only overview of confirmed and cancelled reservations across all users.
          </p>
        </div>
        {pageData && (
          <p className="text-sm font-medium text-slate-600">
            {hasActiveFilters
              ? `Showing ${filteredBookings.length} of ${bookingsOnPage.length} on this page (${pageData.totalElements} total)`
              : `${pageData.totalElements} ${pageData.totalElements === 1 ? 'booking' : 'bookings'} total`}
          </p>
        )}
      </div>

      <AdminBookingFilters
        searchQuery={searchQuery}
        onSearchChange={setSearchQuery}
        selectedStatus={selectedStatus}
        onStatusChange={setSelectedStatus}
        onReset={handleResetFilters}
        hasActiveFilters={hasActiveFilters}
      />

      {errorMessage && (
        <Alert variant="error" title="Unable to load bookings">
          <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <span>{errorMessage}</span>
            <Button
              variant="secondary"
              size="sm"
              onClick={() => setRetryToken((prev) => prev + 1)}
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
            <span>Loading bookings...</span>
          </CardContent>
        </Card>
      ) : !errorMessage && bookingsOnPage.length === 0 ? (
        <Card>
          <CardContent className="flex flex-col items-center justify-center py-14 text-center">
            <div className="mb-3 flex h-11 w-11 items-center justify-center rounded-xl bg-slate-100 text-slate-500">
              <ClipboardList className="h-5 w-5" aria-hidden="true" />
            </div>
            <h2 className="text-base font-semibold text-slate-900">No bookings exist</h2>
            <p className="mt-1 max-w-md text-sm text-slate-500">
              No reservations have been created on the platform yet.
            </p>
          </CardContent>
        </Card>
      ) : !errorMessage && filteredBookings.length === 0 ? (
        <Card>
          <CardContent className="flex flex-col items-center justify-center py-14 text-center">
            <div className="mb-3 flex h-11 w-11 items-center justify-center rounded-xl bg-slate-100 text-slate-500">
              <SearchX className="h-5 w-5" aria-hidden="true" />
            </div>
            <h2 className="text-base font-semibold text-slate-900">
              No matching bookings on this page
            </h2>
            <p className="mt-1 max-w-md text-sm text-slate-500">
              Adjust your search or status filter, or navigate to another page.
            </p>
            <Button variant="secondary" size="sm" onClick={handleResetFilters} className="mt-4">
              Clear filters
            </Button>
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
                    <th className="px-5 py-3.5">User</th>
                    <th className="px-5 py-3.5">Resource</th>
                    <th className="px-5 py-3.5">Interval (Local)</th>
                    <th className="px-5 py-3.5">Status</th>
                    <th className="px-5 py-3.5">Created</th>
                    <th className="px-5 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {filteredBookings.map((booking) => (
                    <tr key={booking.bookingId} className="hover:bg-slate-50/70">
                      <td className="px-5 py-4 font-medium text-slate-900">
                        #{booking.bookingId}
                      </td>
                      <td className="px-5 py-4 text-slate-700">User #{booking.userId}</td>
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
                        <Link to={`/admin/bookings/${booking.bookingId}`}>
                          <Button variant="secondary" size="sm">
                            Details
                          </Button>
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </Card>

          {/* Mobile cards */}
          <div className="space-y-3 md:hidden">
            {filteredBookings.map((booking) => (
              <Card key={booking.bookingId}>
                <CardContent className="space-y-3 p-4">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="text-xs text-slate-500">
                        Booking #{booking.bookingId} · User #{booking.userId}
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

                  <div className="border-t border-slate-100 pt-3">
                    <Link to={`/admin/bookings/${booking.bookingId}`}>
                      <Button variant="secondary" size="sm">
                        View Details
                        <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
                      </Button>
                    </Link>
                  </div>
                </CardContent>
              </Card>
            ))}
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
    </div>
  );
}
