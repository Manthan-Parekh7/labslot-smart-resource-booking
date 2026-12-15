import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import axios from 'axios';
import { ArrowLeft, CalendarClock, Loader2 } from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Badge } from '@/components/ui/Badge';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { ResourceStatusBadge } from '@/features/resources/components/ResourceStatusBadge';
import { getResourceById } from '@/features/resources/services/resourceService';
import { extractApiError } from '@/services/apiClient';

function formatLocalTimestamp(value) {
  if (!value) {
    return '—';
  }
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

export function ResourceDetailsPage() {
  const { id } = useParams();
  const [resource, setResource] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorState, setErrorState] = useState(null);
  const [retryToken, setRetryToken] = useState(0);

  useEffect(() => {
    const controller = new AbortController();

    async function loadResource() {
      setIsLoading(true);
      setErrorState(null);

      try {
        const data = await getResourceById(id, controller.signal);
        setResource(data);
      } catch (error) {
        if (axios.isCancel(error) || error.name === 'CanceledError') {
          return;
        }
        const apiError = extractApiError(error);
        if (apiError.status === 404) {
          setErrorState({
            notFound: true,
            message: 'The requested resource could not be found or is not available.',
          });
        } else if (apiError.status === 403) {
          setErrorState({
            notFound: false,
            message: 'You do not have permission to view this resource.',
          });
        } else if (apiError.status >= 500) {
          setErrorState({
            notFound: false,
            message: 'The server encountered an error while loading this resource.',
          });
        } else {
          setErrorState({
            notFound: false,
            message: apiError.message,
          });
        }
      } finally {
        if (!controller.signal.aborted) {
          setIsLoading(false);
        }
      }
    }

    loadResource();
    return () => controller.abort();
  }, [id, retryToken]);

  return (
    <div className="space-y-6">
      <div>
        <Link
          to="/resources"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-600 transition-colors hover:text-slate-900"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to Browse Resources
        </Link>
      </div>

      {isLoading ? (
        <Card>
          <CardContent className="flex items-center justify-center gap-3 py-14 text-sm text-slate-500">
            <Loader2 className="h-5 w-5 animate-spin text-indigo-600" aria-hidden="true" />
            <span>Loading resource details...</span>
          </CardContent>
        </Card>
      ) : errorState ? (
        <Card>
          <CardHeader>
            <CardTitle>
              {errorState.notFound ? 'Resource not found' : 'Unable to load resource'}
            </CardTitle>
            <CardDescription>{errorState.message}</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            {!errorState.notFound && (
              <Alert variant="error">{errorState.message}</Alert>
            )}
            <div className="flex flex-wrap gap-3">
              <Link to="/resources">
                <Button variant="secondary">Return to Browse Resources</Button>
              </Link>
              {!errorState.notFound && (
                <Button onClick={() => setRetryToken((prev) => prev + 1)}>
                  Try again
                </Button>
              )}
            </div>
          </CardContent>
        </Card>
      ) : resource ? (
        <Card>
          <CardHeader className="space-y-4">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
              <div className="space-y-2">
                <div className="flex flex-wrap items-center gap-2">
                  <Badge className="bg-slate-100 text-slate-700 border-slate-200">
                    {resource.category}
                  </Badge>
                  <ResourceStatusBadge status={resource.status} />
                </div>
                <CardTitle className="text-2xl">{resource.name}</CardTitle>
              </div>

              <div className="flex flex-col items-start gap-1.5 sm:items-end">
                <Button disabled title="Availability checking will be enabled in the next milestone">
                  <CalendarClock className="h-4 w-4" aria-hidden="true" />
                  Check Availability
                </Button>
                <span className="text-xs text-slate-500">
                  Availability check coming in next milestone
                </span>
              </div>
            </div>

            <CardDescription className="text-sm leading-relaxed text-slate-600">
              {resource.description || 'No description provided for this resource.'}
            </CardDescription>
          </CardHeader>

          <CardContent>
            <dl className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Resource ID</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{resource.id}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Category</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{resource.category}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Status</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{resource.status}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Created</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">
                  {formatLocalTimestamp(resource.createdAt)}
                </dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Last Updated</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">
                  {formatLocalTimestamp(resource.updatedAt)}
                </dd>
              </div>
            </dl>
          </CardContent>
        </Card>
      ) : null}
    </div>
  );
}
