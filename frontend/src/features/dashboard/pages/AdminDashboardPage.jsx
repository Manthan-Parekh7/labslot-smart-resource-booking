import { Boxes, ClipboardList, Users } from 'lucide-react';
import { RoleDashboardTemplate } from '@/features/dashboard/components/RoleDashboardTemplate';
import { useAuth } from '@/hooks/useAuth';

export function AdminDashboardPage() {
  const { user } = useAuth();

  return (
    <RoleDashboardTemplate
      heading={`Welcome, ${user?.name || 'Administrator'}`}
      subtitle="Administrator workspace for managing university resources, maintenance states, and platform bookings."
      sections={[
        {
          title: 'Manage Resources',
          description: 'Create resources and update operational status',
          icon: Boxes,
          placeholderText:
            'Resource creation, metadata editing, and ACTIVE/MAINTENANCE/INACTIVE controls will appear here.',
        },
        {
          title: 'All Bookings',
          description: 'Monitor confirmed and cancelled bookings',
          icon: ClipboardList,
          placeholderText:
            'System-wide booking oversight will appear here once the booking management view is connected.',
        },
        {
          title: 'User Directory',
          description: 'University accounts and roles',
          icon: Users,
          placeholderText:
            'User directory and role administration views are scheduled for a future milestone.',
        },
      ]}
    />
  );
}
