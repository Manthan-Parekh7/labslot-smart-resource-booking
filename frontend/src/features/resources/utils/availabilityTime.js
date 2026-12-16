export function getTodayLocalDateString(now = new Date()) {
  const year = now.getFullYear();
  const month = String(now.getMonth() + 1).padStart(2, '0');
  const day = String(now.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

export function parseLocalDateTime(dateStr, timeStr) {
  if (!dateStr || !timeStr) {
    return null;
  }

  const dateParts = dateStr.split('-').map(Number);
  const timeParts = timeStr.split(':').map(Number);
  if (
    dateParts.length !== 3 ||
    timeParts.length < 2 ||
    dateParts.some(Number.isNaN) ||
    timeParts.some(Number.isNaN)
  ) {
    return null;
  }

  const [year, month, day] = dateParts;
  const [hours, minutes, seconds = 0] = timeParts;
  const localDate = new Date(year, month - 1, day, hours, minutes, seconds, 0);

  if (
    Number.isNaN(localDate.getTime()) ||
    localDate.getFullYear() !== year ||
    localDate.getMonth() !== month - 1 ||
    localDate.getDate() !== day ||
    localDate.getHours() !== hours ||
    localDate.getMinutes() !== minutes
  ) {
    return null;
  }

  return localDate;
}

export function formatLocalInterval(startIso, endIso) {
  if (!startIso || !endIso) {
    return '';
  }
  const start = new Date(startIso);
  const end = new Date(endIso);
  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) {
    return '';
  }

  const sameLocalDay =
    start.getFullYear() === end.getFullYear() &&
    start.getMonth() === end.getMonth() &&
    start.getDate() === end.getDate();

  const datePart = start.toLocaleDateString(undefined, {
    year: 'numeric',
    month: 'short',
    day: 'numeric',
  });
  const startTimePart = start.toLocaleTimeString(undefined, {
    hour: '2-digit',
    minute: '2-digit',
  });
  const endTimePart = end.toLocaleTimeString(undefined, {
    hour: '2-digit',
    minute: '2-digit',
  });

  if (sameLocalDay) {
    return `${datePart}, ${startTimePart} – ${endTimePart}`;
  }
  return `${start.toLocaleString()} – ${end.toLocaleString()}`;
}

export function formatLocalDateTime(isoString) {
  if (!isoString) {
    return '—';
  }
  const date = new Date(isoString);
  return Number.isNaN(date.getTime()) ? isoString : date.toLocaleString();
}

export function isBookingCancellable(booking, nowMs = Date.now()) {
  if (!booking || booking.status !== 'CONFIRMED' || !booking.startTime) {
    return false;
  }
  const startMs = Date.parse(booking.startTime);
  if (Number.isNaN(startMs)) {
    return false;
  }
  return nowMs < startMs;
}
