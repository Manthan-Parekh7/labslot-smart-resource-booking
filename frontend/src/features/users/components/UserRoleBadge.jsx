import { Badge } from '@/components/ui/Badge';

export function UserRoleBadge({ role, className }) {
  return (
    <Badge variant={role} className={className}>
      {role}
    </Badge>
  );
}
