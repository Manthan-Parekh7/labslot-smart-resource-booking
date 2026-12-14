import { CalendarCheck2, Compass, UserCircle2 } from 'lucide-react';
import { RoleDashboardTemplate } from '@/features/dashboard/components/RoleDashboardTemplate';
import { useAuth } from '@/hooks/useAuth';

export function FacultyDashboardPage() {
  const { user } = useAuth();

  return (
    <RoleDashboardTemplate
      heading={`Welcome, ${user?.name || 'Faculty'}`}
      subtitle="Faculty workspace for reserving shared university laboratories and instructional equipment."
      sections={[
        {
          title: 'Browse Resources',
          description: 'Check active facilities and time slots',
          icon: Compass,
          placeholderText:
            'Resource browsing and interval availability checks will appear here in the next milestone.',
        },
        {
          title: 'My Bookings',
          description: 'View and manage your reservations',
          icon: CalendarCheck2,
          placeholderText:
            'Your confirmed and cancelled reservations will appear here once booking UI is connected.',
        },
        {
          title: 'Account Summary',
          description: 'Authenticated faculty profile',
          icon: UserCircle2,
          placeholderText: `Signed in as ${user?.email || 'faculty'} (FACULTY).`,
        },
      ]}
    />
  );
}
