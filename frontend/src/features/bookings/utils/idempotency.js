const PENDING_BOOKING_PREFIX = 'labslot_pending_booking:';
const MAX_KEY_LENGTH = 100;

export function generateIdempotencyKey() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }

  if (typeof crypto !== 'undefined' && typeof crypto.getRandomValues === 'function') {
    const bytes = new Uint8Array(16);
    crypto.getRandomValues(bytes);
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
    return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
  }

  throw new Error('Secure random generator is unavailable in this browser.');
}

function buildPayloadKey({ resourceId, startTime, endTime }) {
  return `${resourceId}|${startTime}|${endTime}`;
}

function getStorageKey(userId) {
  return `${PENDING_BOOKING_PREFIX}${userId}`;
}

function isValidAttempt(item) {
  return (
    item &&
    typeof item === 'object' &&
    typeof item.payloadKey === 'string' &&
    item.payloadKey.length > 0 &&
    typeof item.idempotencyKey === 'string' &&
    item.idempotencyKey.trim().length > 0 &&
    item.idempotencyKey.length <= MAX_KEY_LENGTH
  );
}

function readPendingAttempts(storageKey) {
  try {
    const raw = sessionStorage.getItem(storageKey);
    if (!raw) {
      return [];
    }
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) {
      return [];
    }
    return parsed.filter(isValidAttempt);
  } catch {
    return [];
  }
}

function writePendingAttempts(storageKey, attempts) {
  try {
    if (attempts.length === 0) {
      sessionStorage.removeItem(storageKey);
    } else {
      sessionStorage.setItem(storageKey, JSON.stringify(attempts));
    }
  } catch {
    // Ignore storage write failures and allow in-memory key usage.
  }
}

export function getOrCreateIdempotencyKey(userId, payload) {
  const payloadKey = buildPayloadKey(payload);
  if (!userId) {
    return generateIdempotencyKey();
  }

  const storageKey = getStorageKey(userId);
  const attempts = readPendingAttempts(storageKey);
  const existing = attempts.find((item) => item.payloadKey === payloadKey);
  if (existing) {
    return existing.idempotencyKey;
  }

  const idempotencyKey = generateIdempotencyKey();
  writePendingAttempts(storageKey, [...attempts, { payloadKey, idempotencyKey }]);
  return idempotencyKey;
}

export function clearPendingIdempotencyKey(userId, payload) {
  if (!userId) {
    return;
  }

  const storageKey = getStorageKey(userId);
  if (!payload) {
    try {
      sessionStorage.removeItem(storageKey);
    } catch {
      // Ignore storage errors.
    }
    return;
  }

  const payloadKey = buildPayloadKey(payload);
  const attempts = readPendingAttempts(storageKey);
  const remaining = attempts.filter((item) => item.payloadKey !== payloadKey);
  writePendingAttempts(storageKey, remaining);
}
