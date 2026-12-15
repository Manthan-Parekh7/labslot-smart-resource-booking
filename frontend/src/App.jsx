import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AppShell } from '@/components/layout/AppShell';
import { AuthProvider } from '@/context/AuthContext';
import { getDashboardPathForRole } from '@/context/authState';
import { LoginPage } from '@/features/auth/pages/LoginPage';
import { RegisterPage } from '@/features/auth/pages/RegisterPage';
import { AdminDashboardPage } from '@/features/dashboard/pages/AdminDashboardPage';
import { FacultyDashboardPage } from '@/features/dashboard/pages/FacultyDashboardPage';
import { NotFoundPage } from '@/features/dashboard/pages/NotFoundPage';
import { PlaceholderPage } from '@/features/dashboard/pages/PlaceholderPage';
import { StudentDashboardPage } from '@/features/dashboard/pages/StudentDashboardPage';
import { UnauthorizedPage } from '@/features/dashboard/pages/UnauthorizedPage';
import { ResourceBrowsePage } from '@/features/resources/pages/ResourceBrowsePage';
import { ResourceDetailsPage } from '@/features/resources/pages/ResourceDetailsPage';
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
              </Route>

              <Route element={<ProtectedRoute allowedRoles={['STUDENT', 'FACULTY']} />}>
                <Route
                  path="/bookings/me"
                  element={
                    <PlaceholderPage
                      title="My Bookings"
                      description="View your confirmed reservations and cancel eligible bookings."
                    />
                  }
                />
              </Route>

              <Route element={<ProtectedRoute allowedRoles={['ADMIN']} />}>
                <Route path="/admin/dashboard" element={<AdminDashboardPage />} />
                <Route
                  path="/admin/resources"
                  element={
                    <PlaceholderPage
                      title="Manage Resources"
                      description="Create resources, update metadata, and manage operational status."
                    />
                  }
                />
                <Route
                  path="/admin/bookings"
                  element={
                    <PlaceholderPage
                      title="All Bookings"
                      description="Inspect all university resource reservations across users."
                    />
                  }
                />
                <Route
                  path="/admin/users"
                  element={
                    <PlaceholderPage
                      title="Users"
                      description="University user accounts and role assignments."
                    />
                  }
                />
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
