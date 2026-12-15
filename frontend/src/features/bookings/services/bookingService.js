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
