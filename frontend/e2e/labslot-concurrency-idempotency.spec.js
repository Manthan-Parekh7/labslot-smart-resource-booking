import crypto from 'node:crypto';
import { expect, test } from '@playwright/test';

const API_BASE_URL = process.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1';
const TEST_PASSWORD = process.env.PW_E2E_PASSWORD || 'LabSlotE2E!2026';

const ACCOUNTS = {
  student: 'pw.student@labslot.local',
  faculty: 'pw.faculty@labslot.local',
  admin: 'pw.admin@labslot.local',
};

// Use far-future deterministic-offset slots unique to this run so tests never collide with happy-path slots.
const RUN_ID = Date.now();
const BASE_FUTURE_MS = Date.UTC(2028, 5, 15, 8, 0, 0) + (RUN_ID % 1_000_000) * 60_000;

function isoAtOffsetHours(offsetHours) {
  return new Date(BASE_FUTURE_MS + offsetHours * 3_600_000).toISOString();
}

async function loginThroughUi(page, email) {
  await page.goto('/login');
  await page.getByLabel('Email address').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(TEST_PASSWORD);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page).not.toHaveURL(/\/login$/);
}

async function submitBookingFromBrowserPage(page, apiBaseUrl, payload, idempotencyKey) {
  return page.evaluate(
    async ({ baseUrl, body, key }) => {
      const token = sessionStorage.getItem('labslot_access_token');
      const response = await fetch(`${baseUrl}/bookings`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`,
          'Idempotency-Key': key,
        },
        body: JSON.stringify(body),
      });
      const text = await response.text();
      let parsedBody = null;
      try {
        parsedBody = text ? JSON.parse(text) : null;
      } catch {
        parsedBody = text;
      }
      return {
        status: response.status,
        body: parsedBody,
      };
    },
    { baseUrl: apiBaseUrl, body: payload, key: idempotencyKey }
  );
}

async function fetchJsonFromBrowserPage(page, apiBaseUrl, path) {
  return page.evaluate(
    async ({ baseUrl, targetPath }) => {
      const token = sessionStorage.getItem('labslot_access_token');
      const response = await fetch(`${baseUrl}${targetPath}`, {
        headers: {
          Authorization: `Bearer ${token}`,
        },
      });
      return {
        status: response.status,
        body: await response.json(),
      };
    },
    { baseUrl: apiBaseUrl, targetPath: path }
  );
}

test.describe.serial('LabSlot Concurrency & Idempotency Browser E2E', () => {
  let dedicatedResourceId = null;
  const dedicatedResourceName = `PW Concurrency Lab ${RUN_ID}`;
  const createdBookingIds = [];

  test.beforeAll(async ({ browser }) => {
    const adminContext = await browser.newContext();
    const adminPage = await adminContext.newPage();
    await loginThroughUi(adminPage, ACCOUNTS.admin);

    const created = await adminPage.evaluate(
      async ({ baseUrl, name }) => {
        const token = sessionStorage.getItem('labslot_access_token');
        const response = await fetch(`${baseUrl}/resources`, {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            Authorization: `Bearer ${token}`,
          },
          body: JSON.stringify({
            name,
            category: 'LAB',
            description: 'Dedicated resource for Playwright concurrency and idempotency E2E tests',
          }),
        });
        return {
          status: response.status,
          body: await response.json(),
        };
      },
      { baseUrl: API_BASE_URL, name: dedicatedResourceName }
    );

    expect(created.status).toBe(201);
    expect(created.body.status).toBe('ACTIVE');
    dedicatedResourceId = created.body.id;
    await adminContext.close();
  });

  test.afterAll(async ({ browser }) => {
    if (!dedicatedResourceId) {
      return;
    }
    const adminContext = await browser.newContext();
    const adminPage = await adminContext.newPage();
    try {
      await loginThroughUi(adminPage, ACCOUNTS.admin);

      for (const bookingId of createdBookingIds) {
        await adminPage.evaluate(
          async ({ baseUrl, id }) => {
            const token = sessionStorage.getItem('labslot_access_token');
            await fetch(`${baseUrl}/bookings/${id}/cancel`, {
              method: 'PATCH',
              headers: {
                Authorization: `Bearer ${token}`,
              },
            });
          },
          { baseUrl: API_BASE_URL, id: bookingId }
        );
      }

      await adminPage.evaluate(
        async ({ baseUrl, id }) => {
          const token = sessionStorage.getItem('labslot_access_token');
          await fetch(`${baseUrl}/resources/${id}/status`, {
            method: 'PATCH',
            headers: {
              'Content-Type': 'application/json',
              Authorization: `Bearer ${token}`,
            },
            body: JSON.stringify({ status: 'INACTIVE' }),
          });
        },
        { baseUrl: API_BASE_URL, id: dedicatedResourceId }
      );

      console.log(
        `[CLEANUP] Cancelled ${createdBookingIds.length} test booking(s) [${createdBookingIds.join(', ')}] and inactivated resource #${dedicatedResourceId}`
      );
    } finally {
      await adminContext.close();
    }
  });

  test('Test 1 — Concurrent booking conflict (two users, same slot, distinct keys)', async ({ browser }, testInfo) => {
    const startTime = isoAtOffsetHours(0);
    const endTime = isoAtOffsetHours(2);
    const payload = { resourceId: dedicatedResourceId, startTime, endTime };
    const studentKey = `pw-conc-student-${crypto.randomUUID()}`;
    const facultyKey = `pw-conc-faculty-${crypto.randomUUID()}`;

    const studentContext = await browser.newContext({ viewport: { width: 1280, height: 800 } });
    const facultyContext = await browser.newContext({ viewport: { width: 1280, height: 800 } });
    const studentPage = await studentContext.newPage();
    const facultyPage = await facultyContext.newPage();

    try {
      await test.step('Authenticate Student and Faculty in independent browser contexts', async () => {
        await Promise.all([
          loginThroughUi(studentPage, ACCOUNTS.student),
          loginThroughUi(facultyPage, ACCOUNTS.faculty),
        ]);
        await Promise.all([
          studentPage.goto(`/resources/${dedicatedResourceId}`),
          facultyPage.goto(`/resources/${dedicatedResourceId}`),
        ]);
        await expect(studentPage.getByText(dedicatedResourceName)).toBeVisible();
        await expect(facultyPage.getByText(dedicatedResourceName)).toBeVisible();
      });

      const [studentRes, facultyRes] = await test.step('Launch concurrent POST /bookings requests via Promise.all', async () =>
        Promise.all([
          submitBookingFromBrowserPage(studentPage, API_BASE_URL, payload, studentKey),
          submitBookingFromBrowserPage(facultyPage, API_BASE_URL, payload, facultyKey),
        ])
      );

      const summary = [
        {
          user: ACCOUNTS.student,
          resourceId: dedicatedResourceId,
          interval: `${startTime} -> ${endTime}`,
          idempotencyKey: studentKey,
          status: studentRes.status,
          bookingId: studentRes.body?.bookingId ?? null,
          body: studentRes.body,
        },
        {
          user: ACCOUNTS.faculty,
          resourceId: dedicatedResourceId,
          interval: `${startTime} -> ${endTime}`,
          idempotencyKey: facultyKey,
          status: facultyRes.status,
          bookingId: facultyRes.body?.bookingId ?? null,
          body: facultyRes.body,
        },
      ];
      console.log('[TEST 1 - CONCURRENT BOOKING CONFLICT]', JSON.stringify(summary));
      await testInfo.attach('concurrent-booking-conflict-responses', {
        body: JSON.stringify(summary, null, 2),
        contentType: 'application/json',
      });

      await test.step('Verify exactly one HTTP 201 and one HTTP 409, with one CONFIRMED booking', async () => {
        const statuses = [studentRes.status, facultyRes.status].sort((a, b) => a - b);
        expect(statuses).toEqual([201, 409]);

        const winner = studentRes.status === 201 ? studentRes : facultyRes;
        expect(winner.body.status).toBe('CONFIRMED');
        expect(typeof winner.body.bookingId).toBe('number');
        createdBookingIds.push(winner.body.bookingId);

        // Confirm availability now reports TIME_SLOT_UNAVAILABLE
        const availRes = await fetchJsonFromBrowserPage(
          studentPage,
          API_BASE_URL,
          `/resources/${dedicatedResourceId}/availability?startTime=${encodeURIComponent(startTime)}&endTime=${encodeURIComponent(endTime)}`
        );
        expect(availRes.status).toBe(200);
        expect(availRes.body.available).toBe(false);
        expect(availRes.body.reason).toBe('TIME_SLOT_UNAVAILABLE');
      });
    } finally {
      await studentContext.close();
      await facultyContext.close();
    }
  });

  test('Test 2 — Concurrent idempotency replay (same user, same key, identical payload)', async ({ browser }, testInfo) => {
    const startTime = isoAtOffsetHours(4);
    const endTime = isoAtOffsetHours(6);
    const payload = { resourceId: dedicatedResourceId, startTime, endTime };
    const sharedKey = `pw-idem-replay-${crypto.randomUUID()}`;

    const context1 = await browser.newContext({ viewport: { width: 1280, height: 800 } });
    const context2 = await browser.newContext({ viewport: { width: 1280, height: 800 } });
    const page1 = await context1.newPage();
    const page2 = await context2.newPage();

    try {
      await test.step('Authenticate two browser contexts as the same student user', async () => {
        await Promise.all([
          loginThroughUi(page1, ACCOUNTS.student),
          loginThroughUi(page2, ACCOUNTS.student),
        ]);
        await Promise.all([
          page1.goto(`/resources/${dedicatedResourceId}`),
          page2.goto(`/resources/${dedicatedResourceId}`),
        ]);
      });

      const [res1, res2] = await test.step('Submit concurrent identical requests with the same Idempotency-Key', async () =>
        Promise.all([
          submitBookingFromBrowserPage(page1, API_BASE_URL, payload, sharedKey),
          submitBookingFromBrowserPage(page2, API_BASE_URL, payload, sharedKey),
        ])
      );

      const summary = [
        {
          page: 'context-1',
          user: ACCOUNTS.student,
          resourceId: dedicatedResourceId,
          interval: `${startTime} -> ${endTime}`,
          idempotencyKey: sharedKey,
          status: res1.status,
          bookingId: res1.body?.bookingId ?? null,
          body: res1.body,
        },
        {
          page: 'context-2',
          user: ACCOUNTS.student,
          resourceId: dedicatedResourceId,
          interval: `${startTime} -> ${endTime}`,
          idempotencyKey: sharedKey,
          status: res2.status,
          bookingId: res2.body?.bookingId ?? null,
          body: res2.body,
        },
      ];
      console.log('[TEST 2 - CONCURRENT IDEMPOTENCY REPLAY]', JSON.stringify(summary));
      await testInfo.attach('concurrent-idempotency-replay-responses', {
        body: JSON.stringify(summary, null, 2),
        contentType: 'application/json',
      });

      await test.step('Assert both return HTTP 201 with identical bookingId and no duplicate booking exists', async () => {
        expect(res1.status).toBe(201);
        expect(res2.status).toBe(201);
        expect(res1.body.bookingId).toBe(res2.body.bookingId);
        expect(res1.body.status).toBe('CONFIRMED');
        createdBookingIds.push(res1.body.bookingId);

        const myBookings = await fetchJsonFromBrowserPage(
          page1,
          API_BASE_URL,
          '/bookings/me?page=0&size=50&sort=createdAt,desc'
        );
        expect(myBookings.status).toBe(200);
        const matchingBookings = myBookings.body.content.filter(
          (b) =>
            b.resourceId === dedicatedResourceId &&
            Date.parse(b.startTime) === Date.parse(startTime) &&
            Date.parse(b.endTime) === Date.parse(endTime)
        );
        expect(matchingBookings).toHaveLength(1);
        expect(matchingBookings[0].bookingId).toBe(res1.body.bookingId);
      });
    } finally {
      await context1.close();
      await context2.close();
    }
  });

  test('Test 3 — Idempotency key reused with a different payload returns HTTP 409', async ({ browser }, testInfo) => {
    const firstStart = isoAtOffsetHours(8);
    const firstEnd = isoAtOffsetHours(10);
    const secondStart = isoAtOffsetHours(12);
    const secondEnd = isoAtOffsetHours(14);
    const reusedKey = `pw-idem-mismatch-${crypto.randomUUID()}`;

    const context = await browser.newContext({ viewport: { width: 1280, height: 800 } });
    const page = await context.newPage();

    try {
      await test.step('Authenticate student and open dedicated resource page', async () => {
        await loginThroughUi(page, ACCOUNTS.student);
        await page.goto(`/resources/${dedicatedResourceId}`);
      });

      const firstRes = await test.step('Submit initial valid booking with unique Idempotency-Key', async () =>
        submitBookingFromBrowserPage(
          page,
          API_BASE_URL,
          { resourceId: dedicatedResourceId, startTime: firstStart, endTime: firstEnd },
          reusedKey
        )
      );

      expect(firstRes.status).toBe(201);
      const originalBookingId = firstRes.body.bookingId;
      createdBookingIds.push(originalBookingId);

      const secondRes = await test.step('Reuse same Idempotency-Key with different booking interval', async () =>
        submitBookingFromBrowserPage(
          page,
          API_BASE_URL,
          { resourceId: dedicatedResourceId, startTime: secondStart, endTime: secondEnd },
          reusedKey
        )
      );

      const summary = [
        {
          attempt: 1,
          user: ACCOUNTS.student,
          resourceId: dedicatedResourceId,
          interval: `${firstStart} -> ${firstEnd}`,
          idempotencyKey: reusedKey,
          status: firstRes.status,
          bookingId: originalBookingId,
          body: firstRes.body,
        },
        {
          attempt: 2,
          user: ACCOUNTS.student,
          resourceId: dedicatedResourceId,
          interval: `${secondStart} -> ${secondEnd}`,
          idempotencyKey: reusedKey,
          status: secondRes.status,
          bookingId: null,
          body: secondRes.body,
        },
      ];
      console.log('[TEST 3 - IDEMPOTENCY KEY MISMATCH]', JSON.stringify(summary));
      await testInfo.attach('idempotency-mismatch-responses', {
        body: JSON.stringify(summary, null, 2),
        contentType: 'application/json',
      });

      await test.step('Assert HTTP 409 mismatch, original booking unchanged, and no second booking created', async () => {
        expect(secondRes.status).toBe(409);

        const originalBooking = await fetchJsonFromBrowserPage(
          page,
          API_BASE_URL,
          `/bookings/${originalBookingId}`
        );
        expect(originalBooking.status).toBe(200);
        expect(originalBooking.body.status).toBe('CONFIRMED');
        expect(Date.parse(originalBooking.body.startTime)).toBe(Date.parse(firstStart));
        expect(Date.parse(originalBooking.body.endTime)).toBe(Date.parse(firstEnd));

        const secondSlotAvail = await fetchJsonFromBrowserPage(
          page,
          API_BASE_URL,
          `/resources/${dedicatedResourceId}/availability?startTime=${encodeURIComponent(secondStart)}&endTime=${encodeURIComponent(secondEnd)}`
        );
        expect(secondSlotAvail.status).toBe(200);
        expect(secondSlotAvail.body.available).toBe(true);
      });
    } finally {
      await context.close();
    }
  });
});
