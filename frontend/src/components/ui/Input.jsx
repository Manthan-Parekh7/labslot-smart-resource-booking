import { cn } from '@/lib/utils';

export function Input({ className, hasError = false, ...props }) {
  return (
    <input
      className={cn(
        'block w-full rounded-lg border bg-white px-3.5 py-2.5 text-sm text-slate-900 placeholder:text-slate-400 transition-colors focus:outline-none focus:ring-2 focus:ring-offset-0 disabled:cursor-not-allowed disabled:bg-slate-50',
        hasError
          ? 'border-red-400 focus:border-red-500 focus:ring-red-200'
          : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-100',
        className
      )}
      {...props}
    />
  );
}

export function Label({ children, className, htmlFor, ...props }) {
  return (
    <label
      htmlFor={htmlFor}
      className={cn('block text-sm font-medium text-slate-700', className)}
      {...props}
    >
      {children}
    </label>
  );
}
