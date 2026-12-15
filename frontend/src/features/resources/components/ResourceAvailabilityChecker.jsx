import { useEffect, useRef, useState } from 'react';
import axios from 'axios';
import { CalendarCheck2, CalendarClock, Loader2 } from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { Input, Label } from '@/components/ui/Input';
import { BookingConfirmationDialog } from '@/features/bookings/components/BookingConfirmationDialog';
import { BookingSuccess } from '@/features/bookings/components/BookingSuccess';
import {
  classifyBookingError,
  createBooking,
} from '@/features/bookings/services/bookingService';
import {
  clearPendingIdempotencyKey,
  getOrCreateIdempotencyKey,
} from '@/features/bookings/utils/idempotency';
import { checkResourceAvailability } from '@/features/resources/services/resourceService';
import {
  formatLocalInterval,
  getTodayLocalDateString,
  parseLocalDateTime,
} from '@/features/resources/utils/availabilityTime';
import { useAuth } from '@/hooks/useAuth';
import { extractApiError } from '@/services/apiClient';

function formatApiErrorMessage(apiError) {
  switch (apiError.status) {
    case 400:
      return apiError.message || 'Invalid date or time interval selected.';
    case 403:
      return 'You do not have permission to check availability for this resource.';
    case 404:
      return 'This resource could not be found or is not currently available.';
    default:
      if (apiError.status >= 500) {
        return 'The server encountered an error while checking availability. Please try again.';
      }
      return apiError.message;
  }
}

function getUnavailableDisplay(reason) {
  switch (reason) {
    case 'TIME_SLOT_UNAVAILABLE':
      return {
        variant: 'error',
        title: 'Time slot unavailable',
        message: 'This time slot is already booked. Please choose another time.',
      };
    case 'RESOURCE_MAINTENANCE':
      return {
        variant: 'info',
        title: 'Resource under maintenance',
        message: 'This resource is currently under maintenance.',
      };
    case 'RESOURCE_INACTIVE':
      return {
        variant: 'error',
        title: 'Resource inactive',
        message: 'This resource is currently inactive.',
      };
    default:
      return {
        variant: 'error',
        title: 'Resource unavailable',
        message: 'This resource is not available for the selected time interval.',
      };
  }
}

export function ResourceAvailabilityChecker({ resource }) {
  const { user } = useAuth();
  const todayLocalDate = getTodayLocalDateString();

  const [date, setDate] = useState(todayLocalDate);
  const [startTime, setStartTime] = useState('');
  const [endTime, setEndTime] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [isChecking, setIsChecking] = useState(false);
  const [availabilityResult, setAvailabilityResult] = useState(null);
  const [apiErrorMessage, setApiErrorMessage] = useState('');

  const [isBookingDialogOpen, setIsBookingDialogOpen] = useState(false);
  const [isBookingSubmitting, setIsBookingSubmitting] = useState(false);
  const [bookingErrorInfo, setBookingErrorInfo] = useState(null);
  const [confirmedBooking, setConfirmedBooking] = useState(null);

  const abortControllerRef = useRef(null);
  const activeRequestIdRef = useRef(0);
  const bookingAbortRef = useRef(null);

  useEffect(() => {
    return () => {
      activeRequestIdRef.current += 1;
      abortControllerRef.current?.abort();
      abortControllerRef.current = null;
      bookingAbortRef.current?.abort();
      bookingAbortRef.current = null;
    };
  }, []);

  const clearStaleState = (fieldName) => {
    activeRequestIdRef.current += 1;
    abortControllerRef.current?.abort();
    abortControllerRef.current = null;
    setIsChecking(false);
    setAvailabilityResult(null);
    setApiErrorMessage('');
    setIsBookingDialogOpen(false);
    setBookingErrorInfo(null);
    if (fieldName) {
      setFieldErrors((prev) => {
        if (!prev[fieldName] && !prev.interval) {
          return prev;
        }
        const next = { ...prev };
        delete next[fieldName];
        delete next.interval;
        return next;
      });
    }
  };

  const validateAndBuildUtcRange = () => {
    const errors = {};

    if (!date) {
      errors.date = 'Please select a date.';
    }
    if (!startTime) {
      errors.startTime = 'Please select a start time.';
    }
    if (!endTime) {
      errors.endTime = 'Please select an end time.';
    }

    if (Object.keys(errors).length > 0) {
      return { errors, startIso: null, endIso: null };
    }

    const startLocal = parseLocalDateTime(date, startTime);
    const endLocal = parseLocalDateTime(date, endTime);

    if (!startLocal) {
      errors.startTime = 'Enter a valid start date and time.';
    }
    if (!endLocal) {
      errors.endTime = 'Enter a valid end date and time.';
    }
    if (Object.keys(errors).length > 0) {
      return { errors, startIso: null, endIso: null };
    }

    if (startLocal.getTime() < Date.now()) {
      errors.startTime = 'Start date and time cannot be in the past.';
    }
    if (startLocal.getTime() >= endLocal.getTime()) {
      errors.endTime = 'End time must be strictly after start time.';
    }

    if (Object.keys(errors).length > 0) {
      return { errors, startIso: null, endIso: null };
    }

    return {
      errors: {},
      startIso: startLocal.toISOString(),
      endIso: endLocal.toISOString(),
    };
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    if (isChecking) {
      return;
    }

    const { errors, startIso, endIso } = validateAndBuildUtcRange();
    if (Object.keys(errors).length > 0) {
      setFieldErrors(errors);
      setAvailabilityResult(null);
      setApiErrorMessage('');
      return;
    }

    abortControllerRef.current?.abort();
    const requestId = ++activeRequestIdRef.current;
    const controller = new AbortController();
    abortControllerRef.current = controller;

    setFieldErrors({});
    setAvailabilityResult(null);
    setApiErrorMessage('');
    setIsChecking(true);

    try {
      const data = await checkResourceAvailability(
        resource.id,
        startIso,
        endIso,
        controller.signal
      );
      if (requestId === activeRequestIdRef.current && !controller.signal.aborted) {
        setAvailabilityResult(data);
      }
    } catch (error) {
      if (axios.isCancel(error) || error.name === 'CanceledError') {
        return;
      }
      if (requestId === activeRequestIdRef.current && !controller.signal.aborted) {
        const apiError = extractApiError(error);
        setApiErrorMessage(formatApiErrorMessage(apiError));
      }
    } finally {
      if (requestId === activeRequestIdRef.current && !controller.signal.aborted) {
        setIsChecking(false);
        abortControllerRef.current = null;
      }
    }
  };

  const handleConfirmBooking = async () => {
    if (isBookingSubmitting || availabilityResult?.available !== true) {
      return;
    }

    const payload = {
      resourceId: resource.id,
      startTime: availabilityResult.startTime,
      endTime: availabilityResult.endTime,
    };

    const idempotencyKey = getOrCreateIdempotencyKey(user?.id, payload);
    const controller = new AbortController();
    bookingAbortRef.current = controller;

    setIsBookingSubmitting(true);
    setBookingErrorInfo(null);

    try {
      const created = await createBooking(payload, idempotencyKey, controller.signal);
      if (!controller.signal.aborted) {
        clearPendingIdempotencyKey(user?.id, payload);
        setIsBookingDialogOpen(false);
        setAvailabilityResult(null);
        setConfirmedBooking(created);
      }
    } catch (error) {
      if (axios.isCancel(error) || error.name === 'CanceledError') {
        return;
      }
      if (!controller.signal.aborted) {
        const apiError = extractApiError(error);
        const classified = classifyBookingError(apiError);
        // Preserve the pending idempotency key on retryable network/5xx errors or mismatch;
        // retire it only on definitive non-retryable outcomes (e.g. slot conflict, 400, 403, 404).
        if (!classified.retryable && classified.kind !== 'IDEMPOTENCY_MISMATCH') {
          clearPendingIdempotencyKey(user?.id, payload);
        }
        setBookingErrorInfo(classified);
      }
    } finally {
      if (!controller.signal.aborted) {
        setIsBookingSubmitting(false);
        bookingAbortRef.current = null;
      }
    }
  };

  if (confirmedBooking) {
    return (
      <BookingSuccess
        booking={confirmedBooking}
        resource={resource}
        onBookAnother={() => {
          setConfirmedBooking(null);
          setAvailabilityResult(null);
          setBookingErrorInfo(null);
        }}
      />
    );
  }

  const renderResult = () => {
    if (!availabilityResult) {
      return null;
    }

    const intervalLabel = formatLocalInterval(
      availabilityResult.startTime,
      availabilityResult.endTime
    );

    if (availabilityResult.available === true) {
      return (
        <div className="space-y-4">
          <Alert variant="success" title="Available">
            <p>Resource is available for the selected time.</p>
            {intervalLabel && (
              <p className="mt-1 text-xs font-medium text-emerald-900">
                Selected interval (local time): {intervalLabel}
              </p>
            )}
          </Alert>

          <div className="flex flex-col gap-3 rounded-lg border border-indigo-100 bg-indigo-50/50 p-4 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <p className="text-sm font-medium text-slate-900">
                Ready to reserve {resource.name}
              </p>
              <p className="text-xs text-slate-600">{intervalLabel}</p>
            </div>
            <Button
              type="button"
              onClick={() => {
                setBookingErrorInfo(null);
                setIsBookingDialogOpen(true);
              }}
            >
              <CalendarCheck2 className="h-4 w-4" aria-hidden="true" />
              Book Resource
            </Button>
          </div>
        </div>
      );
    }

    const unavailable = getUnavailableDisplay(availabilityResult.reason);
    return (
      <Alert variant={unavailable.variant} title={unavailable.title}>
        <p>{unavailable.message}</p>
        {intervalLabel && (
          <p className="mt-1 text-xs opacity-90">
            Checked interval (local time): {intervalLabel}
          </p>
        )}
      </Alert>
    );
  };

  return (
    <>
      <Card>
        <CardHeader>
          <div className="flex items-center gap-2">
            <CalendarClock className="h-5 w-5 text-indigo-600" aria-hidden="true" />
            <CardTitle className="text-lg">Check Availability &amp; Book</CardTitle>
          </div>
          <CardDescription>
            Select a date and time interval in your local timezone to check whether this resource is open for booking.
          </CardDescription>
        </CardHeader>

        <CardContent>
          <form onSubmit={handleSubmit} noValidate className="space-y-5">
            <div className="grid gap-4 sm:grid-cols-3">
              <div>
                <Label htmlFor="availability-date">Date</Label>
                <Input
                  id="availability-date"
                  type="date"
                  min={todayLocalDate}
                  value={date}
                  onChange={(e) => {
                    setDate(e.target.value);
                    clearStaleState('date');
                  }}
                  hasError={Boolean(fieldErrors.date)}
                  className="mt-1.5"
                />
                {fieldErrors.date && (
                  <p className="mt-1.5 text-xs text-red-600">{fieldErrors.date}</p>
                )}
              </div>

              <div>
                <Label htmlFor="availability-start-time">Start time</Label>
                <Input
                  id="availability-start-time"
                  type="time"
                  value={startTime}
                  onChange={(e) => {
                    setStartTime(e.target.value);
                    clearStaleState('startTime');
                  }}
                  hasError={Boolean(fieldErrors.startTime)}
                  className="mt-1.5"
                />
                {fieldErrors.startTime && (
                  <p className="mt-1.5 text-xs text-red-600">{fieldErrors.startTime}</p>
                )}
              </div>

              <div>
                <Label htmlFor="availability-end-time">End time</Label>
                <Input
                  id="availability-end-time"
                  type="time"
                  value={endTime}
                  onChange={(e) => {
                    setEndTime(e.target.value);
                    clearStaleState('endTime');
                  }}
                  hasError={Boolean(fieldErrors.endTime)}
                  className="mt-1.5"
                />
                {fieldErrors.endTime && (
                  <p className="mt-1.5 text-xs text-red-600">{fieldErrors.endTime}</p>
                )}
              </div>
            </div>

            <div className="flex flex-wrap items-center justify-between gap-3">
              <p className="text-xs text-slate-500">
                Times are interpreted in your browser&apos;s local timezone and checked against UTC reservations.
              </p>
              <Button type="submit" disabled={isChecking}>
                {isChecking ? (
                  <>
                    <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                    Checking availability...
                  </>
                ) : (
                  <>
                    <CalendarClock className="h-4 w-4" aria-hidden="true" />
                    Check Availability
                  </>
                )}
              </Button>
            </div>

            {apiErrorMessage && <Alert variant="error">{apiErrorMessage}</Alert>}
            {renderResult()}
          </form>
        </CardContent>
      </Card>

      <BookingConfirmationDialog
        isOpen={isBookingDialogOpen}
        resource={resource}
        startTime={availabilityResult?.startTime}
        endTime={availabilityResult?.endTime}
        isSubmitting={isBookingSubmitting}
        errorInfo={bookingErrorInfo}
        onConfirm={handleConfirmBooking}
        onClose={() => {
          if (!isBookingSubmitting) {
            setIsBookingDialogOpen(false);
            setBookingErrorInfo(null);
          }
        }}
      />
    </>
  );
}
