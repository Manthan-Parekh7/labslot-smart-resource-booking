import { Badge } from '@/components/ui/Badge';
import { cn } from '@/lib/utils';

const STATUS_STYLES = {
  ACTIVE: 'border-emerald-200 bg-emerald-50 text-emerald-700',
  MAINTENANCE: 'border-amber-200 bg-amber-50 text-amber-800',
  INACTIVE: 'border-slate-200 bg-slate-100 text-slate-600',
};

const DOT_STYLES = {
  ACTIVE: 'bg-emerald-500',
  MAINTENANCE: 'bg-amber-500',
  INACTIVE: 'bg-slate-400',
};

export function ResourceStatusBadge({ status, className }) {
  return (
    <Badge
      className={cn(
        'gap-1.5 font-medium',
        STATUS_STYLES[status] || STATUS_STYLES.INACTIVE,
        className
      )}
    >
      <span
        className={cn('h-1.5 w-1.5 rounded-full', DOT_STYLES[status] || DOT_STYLES.INACTIVE)}
        aria-hidden="true"
      />
      <span>{status}</span>
    </Badge>
  );
}
