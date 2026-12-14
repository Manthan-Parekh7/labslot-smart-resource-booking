import { CalendarCheck2, Compass, UserCircle2 } from 'lucide-react';
import { RoleDashboardTemplate } from '@/features/dashboard/components/RoleDashboardTemplate';
import { useAuth } from '@/hooks/useAuth';

export function StudentDashboardPage() {
  const { user } = useAuth();

  return (
    <RoleDashboardTemplate
      heading={`Welcome, ${user?.name || 'Student'}`}
      subtitle="Student workspace for discovering active university labs and managing your reservations."
      sections={[
        {
          title: 'Browse Resources',
          description: 'Explore active laboratories and equipment',
          icon: Compass,
          placeholderText:
            'Resource catalog and live availability checks will appear here in the next milestone.',
        },
        {
          title: 'My Bookings',
          description: 'Track your confirmed and cancelled slots',
          icon: CalendarCheck2,
          placeholderText:
            'Your upcoming reservations and cancellation actions will appear here once booking UI is connected.',
        },
        {
          title: 'Account Summary',
          description: 'Authenticated student profile',
          icon: UserCircle2,
          placeholderText: `Signed in as ${user?.email || 'student'} (STUDENT).`,
        },
      ]}
    />
  );
}
