import { expect, test } from '@playwright/test';

const TEST_PASSWORD = process.env.PW_E2E_PASSWORD || 'LabSlotE2E!2026';
const ACCOUNTS = {
  student: 'pw.student@labslot.local',
  faculty: 'pw.faculty@labslot.local',
  admin: 'pw.admin@labslot.local',
  registeredStudent: `pw.reg.${Date.now()}@labslot.local`,
};

const RESOURCE_NAME = `PW E2E Optics Lab ${Date.now()}`;

function getTomorrowLocalDateString() {
  const tomorrow = new Date(Date.now() + 24 * 60 * 60 * 1000);
  const y = tomorrow.getFullYear();
  const m = String(tomorrow.getMonth() + 1).padStart(2, '0');
  const d = String(tomorrow.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function attachErrorListeners(page) {
  const consoleErrors = [];
  const pageErrors = [];
  const serverErrors = [];

  page.on('console', (msg) => {
    if (msg.type() === 'error') {
      consoleErrors.push(msg.text());
    }
  });
  page.on('pageerror', (err) => {
    pageErrors.push(err.message);
  });
  page.on('response', (res) => {
    if (res.status() >= 500) {
      serverErrors.push(`${res.status()} ${res.url()}`);
    }
  });

  return { consoleErrors, pageErrors, serverErrors };
}

async function loginThroughUi(page, email) {
  await page.goto('/login');
  await page.getByLabel('Email address').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(TEST_PASSWORD);
  await page.getByRole('button', { name: 'Sign in' }).click();
}

test.describe.serial('LabSlot Full-Stack Browser E2E', () => {
  test('Administrator dashboard, resource management, and user management flows', async ({ page }) => {
    const errors = attachErrorListeners(page);
    await page.setViewportSize({ width: 1280, height: 800 });

    await loginThroughUi(page, ACCOUNTS.admin);
    await expect(page).toHaveURL(/\/admin\/dashboard$/);
    await expect(page.getByText('Total Resources')).toBeVisible();
    await expect(page.getByText('Total Bookings')).toBeVisible();
    await expect(page.getByText('Loading count...')).toHaveCount(0);

    // Resource management: Create -> Edit -> Status (MAINTENANCE -> ACTIVE)
    await page.getByRole('link', { name: 'Manage Resources' }).click();
    await expect(page).toHaveURL(/\/admin\/resources$/);

    await page.getByRole('button', { name: 'Create Resource' }).click();
    const createDialog = page.getByRole('dialog');
    await createDialog.getByLabel('Resource name').fill(RESOURCE_NAME);
    await createDialog.getByLabel('Category').selectOption('LAB');
    await createDialog.getByLabel('Description (optional)').fill('Initial Playwright bench');
    await createDialog.getByRole('button', { name: 'Create Resource' }).click();

    await expect(page.getByText(`Resource "${RESOURCE_NAME}" created with ACTIVE status.`)).toBeVisible();
    const resourceRow = page.locator('tr', { hasText: RESOURCE_NAME });
    await expect(resourceRow).toBeVisible();
    await expect(resourceRow.getByText('ACTIVE')).toBeVisible();

    await resourceRow.getByRole('button', { name: 'Edit' }).click();
    await page.getByLabel('Description (optional)').fill('Updated Playwright bench');
    await page.getByRole('button', { name: 'Save Changes' }).click();
    await expect(page.getByText(`Resource "${RESOURCE_NAME}" metadata updated.`)).toBeVisible();
    await expect(resourceRow.getByText('Updated Playwright bench')).toBeVisible();

    await resourceRow.getByRole('button', { name: 'Status' }).click();
    await page.getByLabel('New status').selectOption('MAINTENANCE');
    await page.getByRole('button', { name: 'Confirm Status Change' }).click();
    await expect(page.getByText(`Resource "${RESOURCE_NAME}" status changed to MAINTENANCE.`)).toBeVisible();
    await expect(resourceRow.getByText('MAINTENANCE')).toBeVisible();

    await resourceRow.getByRole('button', { name: 'Status' }).click();
    await page.getByLabel('New status').selectOption('ACTIVE');
    await page.getByRole('button', { name: 'Confirm Status Change' }).click();
    await expect(page.getByText(`Resource "${RESOURCE_NAME}" status changed to ACTIVE.`)).toBeVisible();

    // User management: List -> Self guard -> Details -> Role change -> Disable/Enable
    await page.getByRole('link', { name: 'Users' }).click();
    await expect(page).toHaveURL(/\/admin\/users$/);

    const adminRow = page.locator('tr', { hasText: ACCOUNTS.admin });
    await expect(adminRow.getByText('You')).toBeVisible();
    await expect(adminRow.getByRole('button', { name: 'Role' })).toHaveCount(0);
    await expect(adminRow.getByRole('button', { name: 'Disable' })).toHaveCount(0);

    const studentRow = page.locator('tr', { hasText: ACCOUNTS.student });
    await studentRow.getByRole('link', { name: 'Details' }).click();
    await expect(page).toHaveURL(/\/admin\/users\/\d+$/);
    await expect(page.getByText(ACCOUNTS.student).first()).toBeVisible();
    await page.getByRole('link', { name: 'Back to Users' }).click();

    await studentRow.getByRole('button', { name: 'Role' }).click();
    await page.getByLabel('New role').selectOption('FACULTY');
    await page.getByRole('button', { name: 'Confirm Role Change' }).click();
    await expect(page.getByText("Updated PW Student's role to FACULTY.")).toBeVisible();

    await studentRow.getByRole('button', { name: 'Role' }).click();
    await page.getByLabel('New role').selectOption('STUDENT');
    await page.getByRole('button', { name: 'Confirm Role Change' }).click();
    await expect(page.getByText("Updated PW Student's role to STUDENT.")).toBeVisible();

    await studentRow.getByRole('button', { name: 'Disable' }).click();
    await expect(page.getByText('The user will no longer be able to log in.')).toBeVisible();
    await page.getByRole('button', { name: 'Confirm Disable Account' }).click();
    await expect(page.getByText("PW Student's account has been disabled.")).toBeVisible();

    await studentRow.getByRole('button', { name: 'Enable' }).click();
    await page.getByRole('button', { name: 'Confirm Enable Account' }).click();
    await expect(page.getByText("PW Student's account has been enabled.")).toBeVisible();

    await page.getByRole('button', { name: 'Log out' }).click();
    await expect(page).toHaveURL(/\/login$/);

    expect(errors.pageErrors).toEqual([]);
    expect(errors.serverErrors).toEqual([]);
    expect(errors.consoleErrors).toEqual([]);
  });

  test('Student registration, protected routes, availability, booking, and cancellation', async ({ page }) => {
    const errors = attachErrorListeners(page);
    await page.setViewportSize({ width: 1280, height: 800 });

    // Unauthenticated protected route redirects to /login
    await page.goto('/student/dashboard');
    await expect(page).toHaveURL(/\/login$/);

    // Student registration
    await page.getByRole('link', { name: 'Create a student account' }).click();
    await expect(page).toHaveURL(/\/register$/);
    await page.getByLabel('Full name').fill('PW Registered Student');
    await page.getByLabel('University email').fill(ACCOUNTS.registeredStudent);
    await page.getByLabel('Password', { exact: true }).fill(TEST_PASSWORD);
    await page.getByRole('button', { name: 'Create student account' }).click();
    await expect(page).toHaveURL(/\/login$/);
    await expect(page.getByText('Student account created')).toBeVisible();

    // Login as PW Student
    await loginThroughUi(page, ACCOUNTS.student);
    await expect(page).toHaveURL(/\/student\/dashboard$/);

    // Admin routes forbidden
    await page.goto('/admin/dashboard');
    await expect(page).toHaveURL(/\/unauthorized$/);
    await expect(page.getByText('Access restricted')).toBeVisible();

    // Browse resources -> details -> availability -> book
    await page.goto('/resources');
    const card = page.locator('div.rounded-xl', { hasText: RESOURCE_NAME }).first();
    await expect(card).toBeVisible();
    await card.getByRole('link', { name: 'View Details' }).click();
    await expect(page).toHaveURL(/\/resources\/\d+$/);

    const tomorrow = getTomorrowLocalDateString();
    await page.getByLabel('Date').fill(tomorrow);
    await page.getByLabel('Start time').fill('10:00');
    await page.getByLabel('End time').fill('12:00');
    await page.getByRole('button', { name: 'Check Availability' }).click();
    await expect(page.getByText('Resource is available for the selected time.')).toBeVisible();

    await page.getByRole('button', { name: 'Book Resource' }).click();
    await expect(page.getByRole('dialog')).toBeVisible();
    await page.getByRole('button', { name: 'Confirm Booking' }).click();
    await expect(page.getByText('Booking Confirmed')).toBeVisible();

    // My Bookings -> Details -> Cancel
    await page.getByRole('link', { name: 'View My Bookings' }).click();
    await expect(page).toHaveURL(/\/bookings\/me$/);
    const bookingRow = page.locator('tr', { hasText: RESOURCE_NAME }).first();
    await expect(bookingRow.getByText('CONFIRMED')).toBeVisible();
    await bookingRow.getByRole('link', { name: 'Details' }).click();
    await expect(page).toHaveURL(/\/bookings\/\d+$/);

    await page.getByRole('button', { name: 'Cancel Booking' }).click();
    await page.getByRole('button', { name: 'Confirm Cancellation' }).click();
    await expect(page.getByText('Cancelled At')).toBeVisible();
    await expect(page.getByText('CANCELLED').first()).toBeVisible();

    await page.getByRole('button', { name: 'Log out' }).click();
    await expect(page).toHaveURL(/\/login$/);

    expect(errors.pageErrors).toEqual([]);
    expect(errors.serverErrors).toEqual([]);
    expect(errors.consoleErrors).toEqual([]);
  });

  test('Faculty rebooks released slot and Admin inspects read-only All Bookings detail', async ({ page }) => {
    const errors = attachErrorListeners(page);
    await page.setViewportSize({ width: 1280, height: 800 });

    await loginThroughUi(page, ACCOUNTS.faculty);
    await expect(page).toHaveURL(/\/faculty\/dashboard$/);

    await page.goto('/admin/resources');
    await expect(page).toHaveURL(/\/unauthorized$/);

    await page.goto('/resources');
    const card = page.locator('div.rounded-xl', { hasText: RESOURCE_NAME }).first();
    await card.getByRole('link', { name: 'View Details' }).click();

    const tomorrow = getTomorrowLocalDateString();
    await page.getByLabel('Date').fill(tomorrow);
    await page.getByLabel('Start time').fill('10:00');
    await page.getByLabel('End time').fill('12:00');
    await page.getByRole('button', { name: 'Check Availability' }).click();
    await expect(page.getByText('Resource is available for the selected time.')).toBeVisible();

    await page.getByRole('button', { name: 'Book Resource' }).click();
    await page.getByRole('button', { name: 'Confirm Booking' }).click();
    await expect(page.getByText('Booking Confirmed')).toBeVisible();
    await page.getByRole('button', { name: 'Log out' }).click();

    // Admin views All Bookings -> Details (read-only, no Cancel Booking button)
    await loginThroughUi(page, ACCOUNTS.admin);
    await expect(page).toHaveURL(/\/admin\/dashboard$/);
    await page.getByRole('link', { name: 'All Bookings', exact: true }).click();
    await expect(page).toHaveURL(/\/admin\/bookings$/);

    const adminBookingRow = page.locator('tr', { hasText: RESOURCE_NAME }).first();
    await expect(adminBookingRow).toBeVisible();
    await adminBookingRow.getByRole('link', { name: 'Details' }).click();
    await expect(page).toHaveURL(/\/admin\/bookings\/\d+$/);
    await expect(page.getByText(/User #\d+/)).toBeVisible();
    await expect(page.getByRole('button', { name: 'Cancel Booking' })).toHaveCount(0);

    expect(errors.pageErrors).toEqual([]);
    expect(errors.serverErrors).toEqual([]);
    expect(errors.consoleErrors).toEqual([]);
  });

  test('Mobile responsive layout, drawer navigation, and form validation', async ({ page }) => {
    const errors = attachErrorListeners(page);
    await page.setViewportSize({ width: 390, height: 844 });

    await loginThroughUi(page, ACCOUNTS.student);
    await expect(page).toHaveURL(/\/student\/dashboard$/);

    await page.getByRole('button', { name: 'Open navigation menu' }).click();
    await page.getByRole('link', { name: 'Browse Resources' }).click();
    await expect(page).toHaveURL(/\/resources$/);

    const hasHorizontalOverflow = await page.evaluate(
      () => document.documentElement.scrollWidth > document.documentElement.clientWidth
    );
    expect(hasHorizontalOverflow).toBe(false);

    // Validation check on ResourceDetailsPage availability form
    const card = page.locator('div.rounded-xl', { hasText: RESOURCE_NAME }).first();
    await card.getByRole('link', { name: 'View Details' }).click();
    await page.getByRole('button', { name: 'Check Availability' }).click();
    await expect(page.getByText('Please select a start time.')).toBeVisible();
    await expect(page.getByText('Please select an end time.')).toBeVisible();

    expect(errors.pageErrors).toEqual([]);
    expect(errors.serverErrors).toEqual([]);
    expect(errors.consoleErrors).toEqual([]);
  });
});
