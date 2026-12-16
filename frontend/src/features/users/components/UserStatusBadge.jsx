import { Badge } from '@/components/ui/Badge';
import { cn } from '@/lib/utils';

export function UserStatusBadge({ enabled, className }) {
  return (
    <Badge
      className={cn(
        'gap-1.5 font-medium',
        enabled
          ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
          : 'border-slate-200 bg-slate-100 text-slate-600',
        className
      )}
    >
      <span
        className={cn(
          'h-1.5 w-1.5 rounded-full',
          enabled ? 'bg-emerald-500' : 'bg-slate-400'
        )}
        aria-hidden="true"
      />
      <span>{enabled ? 'Enabled' : 'Disabled'}</span>
    </Badge>
  );
}
