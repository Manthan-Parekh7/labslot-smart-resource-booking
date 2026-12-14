import { cn } from '@/lib/utils';

const BADGE_STYLES = {
  STUDENT: 'bg-sky-50 text-sky-700 border-sky-200',
  FACULTY: 'bg-indigo-50 text-indigo-700 border-indigo-200',
  ADMIN: 'bg-amber-50 text-amber-800 border-amber-200',
  NEUTRAL: 'bg-slate-100 text-slate-700 border-slate-200',
};

export function Badge({ children, variant = 'NEUTRAL', className }) {
  return (
    <span
      className={cn(
        'inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-medium',
        BADGE_STYLES[variant] || BADGE_STYLES.NEUTRAL,
        className
      )}
    >
      {children}
    </span>
  );
}
