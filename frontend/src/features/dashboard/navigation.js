import {
  Boxes,
  CalendarCheck2,
  ClipboardList,
  Compass,
  LayoutDashboard,
  UserCircle2,
  Users,
} from 'lucide-react';

export function getNavigationItemsForRole(role) {
  switch (role) {
    case 'ADMIN':
      return [
        { label: 'Dashboard', to: '/admin/dashboard', icon: LayoutDashboard },
        { label: 'My Bookings', to: '/bookings/me', icon: CalendarCheck2 },
        { label: 'Manage Resources', to: '/admin/resources', icon: Boxes },
        { label: 'All Bookings', to: '/admin/bookings', icon: ClipboardList },
        { label: 'Users', to: '/admin/users', icon: Users },
        { label: 'Profile', to: '/profile', icon: UserCircle2 },
      ];
    case 'FACULTY':
      return [
        { label: 'Dashboard', to: '/faculty/dashboard', icon: LayoutDashboard },
        { label: 'Browse Resources', to: '/resources', icon: Compass },
        { label: 'My Bookings', to: '/bookings/me', icon: CalendarCheck2 },
        { label: 'Profile', to: '/profile', icon: UserCircle2 },
      ];
    case 'STUDENT':
    default:
      return [
        { label: 'Dashboard', to: '/student/dashboard', icon: LayoutDashboard },
        { label: 'Browse Resources', to: '/resources', icon: Compass },
        { label: 'My Bookings', to: '/bookings/me', icon: CalendarCheck2 },
        { label: 'Profile', to: '/profile', icon: UserCircle2 },
      ];
  }
}
