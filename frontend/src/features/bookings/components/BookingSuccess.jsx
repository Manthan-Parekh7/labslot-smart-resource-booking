import { Link } from 'react-router-dom';
import { CheckCircle2 } from 'lucide-react';
import { Badge } from '@/components/ui/Badge';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { formatLocalInterval } from '@/features/resources/utils/availabilityTime';

export function BookingSuccess({ booking, resource, onBookAnother }) {
  const intervalLabel = formatLocalInterval(booking.startTime, booking.endTime);

  return (
    <Card className="border-emerald-200">
      <CardHeader className="space-y-3 bg-emerald-50/50">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex items-center gap-2 text-emerald-700">
            <CheckCircle2 className="h-5 w-5" aria-hidden="true" />
            <CardTitle className="text-lg text-emerald-900">Booking Confirmed</CardTitle>
          </div>
          <Badge className="border-emerald-200 bg-emerald-50 text-emerald-700">
            {booking.status}
          </Badge>
        </div>
        <CardDescription className="text-emerald-800">
          Your reservation has been confirmed automatically by LabSlot.
        </CardDescription>
      </CardHeader>

      <CardContent className="space-y-5">
        <dl className="grid gap-4 sm:grid-cols-2">
          <div>
            <dt className="text-xs font-medium text-slate-500 uppercase">Booking ID</dt>
            <dd className="mt-1 text-sm font-semibold text-slate-900">
              #{booking.bookingId}
            </dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-slate-500 uppercase">Resource</dt>
            <dd className="mt-1 text-sm font-medium text-slate-900">{resource.name}</dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-slate-500 uppercase">Status</dt>
            <dd className="mt-1 text-sm font-medium text-slate-900">{booking.status}</dd>
          </div>
          <div>
            <dt className="text-xs font-medium text-slate-500 uppercase">
              Reserved Interval (Local Time)
            </dt>
            <dd className="mt-1 text-sm font-medium text-slate-900">{intervalLabel}</dd>
          </div>
        </dl>

        <div className="flex flex-wrap gap-3 border-t border-slate-100 pt-4">
          <Link to="/bookings/me">
            <Button>View My Bookings</Button>
          </Link>
          <Button variant="secondary" onClick={onBookAnother}>
            Check Another Time Slot
          </Button>
          <Link to="/resources">
            <Button variant="secondary">Browse Resources</Button>
          </Link>
        </div>
      </CardContent>
    </Card>
  );
}
