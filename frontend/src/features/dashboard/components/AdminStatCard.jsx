import { Loader2, RefreshCw } from 'lucide-react';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';

export function AdminStatCard({
  title,
  description,
  icon,
  isLoading,
  value,
  error,
  onRetry,
}) {
  const IconComponent = icon;
  return (
    <Card>
      <CardHeader className="flex flex-row items-start justify-between gap-3 border-b-0 pb-2">
        <div>
          <CardTitle className="text-sm font-medium text-slate-600">{title}</CardTitle>
          <CardDescription className="mt-0.5 text-xs">{description}</CardDescription>
        </div>
        <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-indigo-50 text-indigo-600">
          <IconComponent className="h-4 w-4" aria-hidden="true" />
        </div>
      </CardHeader>

      <CardContent className="pt-2">
        {isLoading ? (
          <div className="flex items-center gap-2 py-2 text-sm text-slate-500">
            <Loader2 className="h-4 w-4 animate-spin text-indigo-600" aria-hidden="true" />
            <span>Loading count...</span>
          </div>
        ) : error ? (
          <div className="space-y-3 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-800">
            <p>{error}</p>
            <Button variant="secondary" size="sm" onClick={onRetry}>
              <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
              Retry
            </Button>
          </div>
        ) : (
          <p className="text-3xl font-semibold tracking-tight text-slate-900">
            {typeof value === 'number' ? value.toLocaleString() : '—'}
          </p>
        )}
      </CardContent>
    </Card>
  );
}
