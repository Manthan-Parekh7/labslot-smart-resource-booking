import { apiClient } from '@/services/apiClient';

export async function createBooking(
  { resourceId, startTime, endTime },
  idempotencyKey,
  signal
) {
  const response = await apiClient.post(
    '/bookings',
    { resourceId, startTime, endTime },
    {
      headers: {
        'Idempotency-Key': idempotencyKey,
      },
      signal,
    }
  );
  return response.data;
}

export async function getMyBookings(
  { page = 0, size = 20, sort = 'createdAt,desc' } = {},
  signal
) {
  const response = await apiClient.get('/bookings/me', {
    params: { page, size, sort },
    signal,
  });
  return response.data;
}

export async function getAllBookings(
  { page = 0, size = 20, sort = 'createdAt,desc' } = {},
  signal
) {
  const response = await apiClient.get('/bookings', {
    params: { page, size, sort },
    signal,
  });
  return response.data;
}

export async function getBookingById(bookingId, signal) {
  const response = await apiClient.get(`/bookings/${bookingId}`, {
    signal,
  });
  return response.data;
}

export async function cancelBooking(bookingId, signal) {
  const response = await apiClient.patch(`/bookings/${bookingId}/cancel`, null, {
    signal,
  });
  return response.data;
}

export function classifyCancellationError(apiError) {
  if (apiError.status === 0) {
    return 'Unable to reach the server while cancelling this booking. Please try again.';
  }
  if (apiError.status === 403) {
    return 'You do not have permission to cancel this booking.';
  }
  if (apiError.status === 404) {
    return 'This booking could not be found.';
  }
  if (apiError.status === 409) {
    const msg = apiError.message || '';
    if (msg.includes('already cancelled')) {
      return 'This booking has already been cancelled.';
    }
    if (msg.includes('start time')) {
      return 'This booking cannot be cancelled because its scheduled start time has already been reached or passed.';
    }
    return msg || 'This booking can no longer be cancelled.';
  }
  if (apiError.status >= 500) {
    return 'The server encountered an error while cancelling this booking. Please try again.';
  }
  return apiError.message || 'Unable to cancel this booking.';
}

export function classifyBookingError(apiError) {
  if (apiError.status === 0) {
    return {
      retryable: true,
      kind: 'NETWORK_ERROR',
      message:
        'Network error while submitting your booking. You can safely retry; your request key has been preserved.',
    };
  }

  if (apiError.status >= 500) {
    return {
      retryable: true,
      kind: 'SERVER_ERROR',
      message:
        'The server encountered an error. You can safely retry; your request key has been preserved.',
    };
  }

  if (apiError.status === 409) {
    const backendMsg = apiError.message || '';
    if (backendMsg.includes('different request payload')) {
      return {
        retryable: false,
        kind: 'IDEMPOTENCY_MISMATCH',
        message:
          'This booking key was already used for a different request. Please close this dialog and re-check availability.',
      };
    }
    if (backendMsg.includes('overlapping')) {
      return {
        retryable: false,
        kind: 'SLOT_CONFLICT',
        message:
          'This time slot is no longer available. Please check availability again and choose another time.',
      };
    }
    if (backendMsg.includes('not active for booking')) {
      return {
        retryable: false,
        kind: 'RESOURCE_NOT_ACTIVE',
        message: 'This resource is no longer active for booking.',
      };
    }
    return {
      retryable: false,
      kind: 'CONFLICT',
      message: backendMsg || 'This booking conflicts with an existing reservation.',
    };
  }

  if (apiError.status === 403) {
    return {
      retryable: false,
      kind: 'FORBIDDEN',
      message: 'You do not have permission to book this resource.',
    };
  }

  if (apiError.status === 404) {
    return {
      retryable: false,
      kind: 'NOT_FOUND',
      message: 'The requested resource could not be found.',
    };
  }

  return {
    retryable: false,
    kind: 'BAD_REQUEST',
    message: apiError.message || 'Unable to create booking. Please check your selection.',
  };
}
