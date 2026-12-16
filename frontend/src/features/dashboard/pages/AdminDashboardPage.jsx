import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import axios from 'axios';
import { ArrowRight, Boxes, CalendarCheck2, ClipboardList } from 'lucide-react';
import { Badge } from '@/components/ui/Badge';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { getAllBookings } from '@/features/bookings/services/bookingService';
import { AdminStatCard } from '@/features/dashboard/components/AdminStatCard';
import { getResources } from '@/features/resources/services/resourceService';
import { useAuth } from '@/hooks/useAuth';
import { extractApiError } from '@/services/apiClient';

function formatStatError(apiError, label) {
  if (apiError.status === 403) {
    return `Administrator permission is required to view ${label}.`;
  }
  if (apiError.status >= 500) {
    return `Server error while loading ${label}. Please retry.`;
  }
  return apiError.message || `Unable to load ${label}.`;
}

export function AdminDashboardPage() {
  const { user } = useAuth();

  const [resourcesStat, setResourcesStat] = useState({
    loading: true,
    value: null,
    error: '',
  });
  const [bookingsStat, setBookingsStat] = useState({
    loading: true,
    value: null,
    error: '',
  });

  const resourcesAbortRef = useRef(null);
  const bookingsAbortRef = useRef(null);

  const loadTotalResources = useCallback(async () => {
    resourcesAbortRef.current?.abort();
    const controller = new AbortController();
    resourcesAbortRef.current = controller;

    setResourcesStat((prev) => ({ ...prev, loading: true, error: '' }));

    try {
      const data = await getResources({ page: 0, size: 1 }, controller.signal);
      if (!controller.signal.aborted) {
        setResourcesStat({
          loading: false,
          value: typeof data?.totalElements === 'number' ? data.totalElements : null,
          error: '',
        });
      }
    } catch (error) {
      if (axios.isCancel(error) || error.name === 'CanceledError') {
        return;
      }
      if (!controller.signal.aborted) {
        const apiError = extractApiError(error);
        setResourcesStat({
          loading: false,
          value: null,
          error: formatStatError(apiError, 'total resources'),
        });
      }
    }
  }, []);

  const loadTotalBookings = useCallback(async () => {
    bookingsAbortRef.current?.abort();
    const controller = new AbortController();
    bookingsAbortRef.current = controller;

    setBookingsStat((prev) => ({ ...prev, loading: true, error: '' }));

    try {
      const data = await getAllBookings({ page: 0, size: 1 }, controller.signal);
      if (!controller.signal.aborted) {
        setBookingsStat({
          loading: false,
          value: typeof data?.totalElements === 'number' ? data.totalElements : null,
          error: '',
        });
      }
    } catch (error) {
      if (axios.isCancel(error) || error.name === 'CanceledError') {
        return;
      }
      if (!controller.signal.aborted) {
        const apiError = extractApiError(error);
        setBookingsStat({
          loading: false,
          value: null,
          error: formatStatError(apiError, 'total bookings'),
        });
      }
    }
  }, []);

  useEffect(() => {
    loadTotalResources();
    loadTotalBookings();

    return () => {
      resourcesAbortRef.current?.abort();
      bookingsAbortRef.current?.abort();
    };
  }, [loadTotalResources, loadTotalBookings]);

  return (
    <div className="space-y-8">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900">
            Welcome, {user?.name || 'Administrator'}
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Manage university laboratories and equipment, maintain operational statuses, and monitor platform-wide reservations.
          </p>
        </div>
        <Badge variant={user?.role}>{user?.role}</Badge>
      </div>

      <section aria-labelledby="admin-overview-heading" className="space-y-4">
        <h2
          id="admin-overview-heading"
          className="text-sm font-semibold tracking-wide text-slate-500 uppercase"
        >
          Platform Overview
        </h2>
        <div className="grid gap-6 sm:grid-cols-2">
          <AdminStatCard
            title="Total Resources"
            description="All registered resources across ACTIVE, MAINTENANCE, and INACTIVE states"
            icon={Boxes}
            isLoading={resourcesStat.loading}
            value={resourcesStat.value}
            error={resourcesStat.error}
            onRetry={loadTotalResources}
          />
          <AdminStatCard
            title="Total Bookings"
            description="All CONFIRMED and CANCELLED reservations across the platform"
            icon={CalendarCheck2}
            isLoading={bookingsStat.loading}
            value={bookingsStat.value}
            error={bookingsStat.error}
            onRetry={loadTotalBookings}
          />
        </div>
      </section>

      <section aria-labelledby="admin-actions-heading" className="space-y-4">
        <h2
          id="admin-actions-heading"
          className="text-sm font-semibold tracking-wide text-slate-500 uppercase"
        >
          Quick Actions
        </h2>
        <div className="grid gap-6 md:grid-cols-2">
          <Card className="flex flex-col justify-between">
            <CardHeader className="flex flex-row items-start justify-between gap-3 space-y-0">
              <div>
                <CardTitle className="text-base">Resource Management</CardTitle>
                <CardDescription>
                  Create resources, edit metadata, and manage ACTIVE, MAINTENANCE, or INACTIVE states.
                </CardDescription>
              </div>
              <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
                <Boxes className="h-4 w-4" aria-hidden="true" />
              </div>
            </CardHeader>
            <CardContent>
              <Link to="/admin/resources">
                <Button variant="secondary">
                  <span>Open Resource Management</span>
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </Button>
              </Link>
            </CardContent>
          </Card>

          <Card className="flex flex-col justify-between">
            <CardHeader className="flex flex-row items-start justify-between gap-3 space-y-0">
              <div>
                <CardTitle className="text-base">All Bookings</CardTitle>
                <CardDescription>
                  Review confirmed and cancelled reservations across all university users.
                </CardDescription>
              </div>
              <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
                <ClipboardList className="h-4 w-4" aria-hidden="true" />
              </div>
            </CardHeader>
            <CardContent>
              <Link to="/admin/bookings">
                <Button variant="secondary">
                  <span>View All Bookings</span>
                  <ArrowRight className="h-4 w-4" aria-hidden="true" />
                </Button>
              </Link>
            </CardContent>
          </Card>
        </div>
      </section>
    </div>
  );
}
