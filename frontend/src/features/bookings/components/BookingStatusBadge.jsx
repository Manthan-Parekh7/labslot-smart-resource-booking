import { Badge } from '@/components/ui/Badge';
import { cn } from '@/lib/utils';

const STATUS_STYLES = {
  CONFIRMED: 'border-emerald-200 bg-emerald-50 text-emerald-700',
  CANCELLED: 'border-slate-200 bg-slate-100 text-slate-600',
};

const DOT_STYLES = {
  CONFIRMED: 'bg-emerald-500',
  CANCELLED: 'bg-slate-400',
};

export function BookingStatusBadge({ status, className }) {
  return (
    <Badge
      className={cn(
        'gap-1.5 font-medium',
        STATUS_STYLES[status] || STATUS_STYLES.CANCELLED,
        className
      )}
    >
      <span
        className={cn('h-1.5 w-1.5 rounded-full', DOT_STYLES[status] || DOT_STYLES.CANCELLED)}
        aria-hidden="true"
      />
      <span>{status}</span>
    </Badge>
  );
}
