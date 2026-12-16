import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AppShell } from '@/components/layout/AppShell';
import { AuthProvider } from '@/context/AuthContext';
import { getDashboardPathForRole } from '@/context/authState';
import { LoginPage } from '@/features/auth/pages/LoginPage';
import { RegisterPage } from '@/features/auth/pages/RegisterPage';
import { AdminBookingsPage } from '@/features/bookings/pages/AdminBookingsPage';
import { BookingDetailsPage } from '@/features/bookings/pages/BookingDetailsPage';
import { MyBookingsPage } from '@/features/bookings/pages/MyBookingsPage';
import { AdminDashboardPage } from '@/features/dashboard/pages/AdminDashboardPage';
import { FacultyDashboardPage } from '@/features/dashboard/pages/FacultyDashboardPage';
import { NotFoundPage } from '@/features/dashboard/pages/NotFoundPage';
import { PlaceholderPage } from '@/features/dashboard/pages/PlaceholderPage';
import { StudentDashboardPage } from '@/features/dashboard/pages/StudentDashboardPage';
import { UnauthorizedPage } from '@/features/dashboard/pages/UnauthorizedPage';
import { AdminResourcesPage } from '@/features/resources/pages/AdminResourcesPage';
import { ResourceBrowsePage } from '@/features/resources/pages/ResourceBrowsePage';
import { ResourceDetailsPage } from '@/features/resources/pages/ResourceDetailsPage';
import { AdminUserDetailsPage } from '@/features/users/pages/AdminUserDetailsPage';
import { AdminUsersPage } from '@/features/users/pages/AdminUsersPage';
import { useAuth } from '@/hooks/useAuth';
import { ProtectedRoute } from '@/routes/ProtectedRoute';
import { PublicOnlyRoute } from '@/routes/PublicOnlyRoute';

function RootRedirect() {
  const { isAuthenticated, user } = useAuth();
  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }
  return <Navigate to={getDashboardPathForRole(user?.role)} replace />;
}

export function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/" element={<RootRedirect />} />

          <Route element={<PublicOnlyRoute />}>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<RegisterPage />} />
          </Route>

          <Route path="/unauthorized" element={<UnauthorizedPage />} />

          <Route element={<ProtectedRoute />}>
            <Route element={<AppShell />}>
              <Route
                path="/profile"
                element={
                  <PlaceholderPage
                    title="Profile"
                    description="Your authenticated LabSlot university account."
                    showAccountDetails
                  />
                }
              />

              <Route element={<ProtectedRoute allowedRoles={['STUDENT']} />}>
                <Route path="/student/dashboard" element={<StudentDashboardPage />} />
              </Route>

              <Route element={<ProtectedRoute allowedRoles={['FACULTY']} />}>
                <Route path="/faculty/dashboard" element={<FacultyDashboardPage />} />
              </Route>

              <Route element={<ProtectedRoute allowedRoles={['STUDENT', 'FACULTY', 'ADMIN']} />}>
                <Route path="/resources" element={<ResourceBrowsePage />} />
                <Route path="/resources/:id" element={<ResourceDetailsPage />} />
                <Route path="/bookings/me" element={<MyBookingsPage />} />
                <Route path="/bookings/:id" element={<BookingDetailsPage />} />
              </Route>

              <Route element={<ProtectedRoute allowedRoles={['ADMIN']} />}>
                <Route path="/admin/dashboard" element={<AdminDashboardPage />} />
                <Route path="/admin/resources" element={<AdminResourcesPage />} />
                <Route path="/admin/bookings" element={<AdminBookingsPage />} />
                <Route
                  path="/admin/bookings/:id"
                  element={
                    <BookingDetailsPage
                      backTo="/admin/bookings"
                      backLabel="Back to All Bookings"
                      showUserId
                      allowCancellation={false}
                    />
                  }
                />
                <Route path="/admin/users" element={<AdminUsersPage />} />
                <Route path="/admin/users/:id" element={<AdminUserDetailsPage />} />
              </Route>
            </Route>
          </Route>

          <Route path="*" element={<NotFoundPage />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}

export default App;
