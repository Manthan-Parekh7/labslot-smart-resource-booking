import { useEffect, useMemo, useState } from 'react';
import axios from 'axios';
import {
  Boxes,
  ChevronLeft,
  ChevronRight,
  Loader2,
  Pencil,
  Plus,
  RefreshCw,
  SearchX,
} from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Badge } from '@/components/ui/Badge';
import { Button } from '@/components/ui/Button';
import { Card, CardContent } from '@/components/ui/Card';
import { ResourceFilters } from '@/features/resources/components/ResourceFilters';
import { ResourceFormDialog } from '@/features/resources/components/ResourceFormDialog';
import { ResourceStatusBadge } from '@/features/resources/components/ResourceStatusBadge';
import { ResourceStatusDialog } from '@/features/resources/components/ResourceStatusDialog';
import {
  createResource,
  getResources,
  updateResource,
  updateResourceStatus,
} from '@/features/resources/services/resourceService';
import { formatLocalDateTime } from '@/features/resources/utils/availabilityTime';
import { extractApiError } from '@/services/apiClient';

const DEFAULT_PAGE_SIZE = 20;
const DEFAULT_SORT = 'createdAt,desc';

function formatLoadError(apiError) {
  if (apiError.status === 403) {
    return 'Administrator permission is required to manage resources.';
  }
  if (apiError.status >= 500) {
    return 'The server encountered an error while loading resources. Please try again.';
  }
  return apiError.message;
}

export function AdminResourcesPage() {
  const [page, setPage] = useState(0);
  const [pageData, setPageData] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState('');
  const [refreshToken, setRefreshToken] = useState(0);

  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('ALL');
  const [successMessage, setSuccessMessage] = useState('');

  const [formDialog, setFormDialog] = useState({
    isOpen: false,
    mode: 'create',
    resource: null,
  });
  const [isFormSubmitting, setIsFormSubmitting] = useState(false);
  const [formErrorState, setFormErrorState] = useState(null);

  const [statusDialogResource, setStatusDialogResource] = useState(null);
  const [isStatusSubmitting, setIsStatusSubmitting] = useState(false);
  const [statusErrorMessage, setStatusErrorMessage] = useState('');

  useEffect(() => {
    const controller = new AbortController();

    async function loadResources() {
      setIsLoading(true);
      setErrorMessage('');

      try {
        const data = await getResources(
          { page, size: DEFAULT_PAGE_SIZE, sort: DEFAULT_SORT },
          controller.signal
        );
        setPageData(data);
      } catch (error) {
        if (axios.isCancel(error) || error.name === 'CanceledError') {
          return;
        }
        const apiError = extractApiError(error);
        setErrorMessage(formatLoadError(apiError));
      } finally {
        if (!controller.signal.aborted) {
          setIsLoading(false);
        }
      }
    }

    loadResources();
    return () => controller.abort();
  }, [page, refreshToken]);

  const resourcesOnPage = useMemo(() => pageData?.content || [], [pageData]);
  const hasActiveFilters = searchQuery.trim().length > 0 || selectedCategory !== 'ALL';

  const filteredResources = useMemo(() => {
    const query = searchQuery.trim().toLowerCase();
    return resourcesOnPage.filter((resource) => {
      const matchesCategory =
        selectedCategory === 'ALL' || resource.category === selectedCategory;
      const matchesSearch =
        !query || (resource.name && resource.name.toLowerCase().includes(query));
      return matchesCategory && matchesSearch;
    });
  }, [resourcesOnPage, searchQuery, selectedCategory]);

  const handleResetFilters = () => {
    setSearchQuery('');
    setSelectedCategory('ALL');
  };

  const handleFormSubmit = async (payload) => {
    if (isFormSubmitting) {
      return;
    }

    setIsFormSubmitting(true);
    setFormErrorState(null);
    setSuccessMessage('');

    try {
      if (formDialog.mode === 'edit' && formDialog.resource) {
        const updated = await updateResource(formDialog.resource.id, payload);
        setSuccessMessage(`Resource "${updated.name}" metadata updated.`);
      } else {
        const created = await createResource(payload);
        setSuccessMessage(`Resource "${created.name}" created with ACTIVE status.`);
        if (page !== 0) {
          setPage(0);
        }
      }
      setFormDialog({ isOpen: false, mode: 'create', resource: null });
      setRefreshToken((prev) => prev + 1);
    } catch (error) {
      const apiError = extractApiError(error);
      setFormErrorState({
        message: apiError.message,
        fieldErrors: apiError.fieldErrors,
      });
    } finally {
      setIsFormSubmitting(false);
    }
  };

  const handleStatusConfirm = async (newStatus) => {
    if (!statusDialogResource || isStatusSubmitting) {
      return;
    }

    setIsStatusSubmitting(true);
    setStatusErrorMessage('');
    setSuccessMessage('');

    try {
      const updated = await updateResourceStatus(statusDialogResource.id, newStatus);
      setSuccessMessage(`Resource "${updated.name}" status changed to ${updated.status}.`);
      setStatusDialogResource(null);
      setRefreshToken((prev) => prev + 1);
    } catch (error) {
      const apiError = extractApiError(error);
      setStatusErrorMessage(apiError.message);
    } finally {
      setIsStatusSubmitting(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900">
            Manage Resources
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Create university resources, update metadata, and control operational availability status.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-3">
          {pageData && (
            <span className="text-sm font-medium text-slate-600">
              {pageData.totalElements}{' '}
              {pageData.totalElements === 1 ? 'resource' : 'resources'} total
            </span>
          )}
          <Button
            onClick={() => {
              setFormErrorState(null);
              setFormDialog({ isOpen: true, mode: 'create', resource: null });
            }}
          >
            <Plus className="h-4 w-4" aria-hidden="true" />
            Create Resource
          </Button>
        </div>
      </div>

      {successMessage && (
        <Alert variant="success" title="Success">
          {successMessage}
        </Alert>
      )}

      <ResourceFilters
        searchQuery={searchQuery}
        onSearchChange={setSearchQuery}
        selectedCategory={selectedCategory}
        onCategoryChange={setSelectedCategory}
        onReset={handleResetFilters}
        hasActiveFilters={hasActiveFilters}
      />

      {errorMessage && (
        <Alert variant="error" title="Unable to load resources">
          <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <span>{errorMessage}</span>
            <Button
              variant="secondary"
              size="sm"
              onClick={() => setRefreshToken((prev) => prev + 1)}
            >
              Try again
            </Button>
          </div>
        </Alert>
      )}

      {isLoading ? (
        <Card>
          <CardContent className="flex items-center justify-center gap-3 py-14 text-sm text-slate-500">
            <Loader2 className="h-5 w-5 animate-spin text-indigo-600" aria-hidden="true" />
            <span>Loading resources...</span>
          </CardContent>
        </Card>
      ) : !errorMessage && resourcesOnPage.length === 0 ? (
        <Card>
          <CardContent className="flex flex-col items-center justify-center py-14 text-center">
            <div className="mb-3 flex h-11 w-11 items-center justify-center rounded-xl bg-slate-100 text-slate-500">
              <Boxes className="h-5 w-5" aria-hidden="true" />
            </div>
            <h2 className="text-base font-semibold text-slate-900">No resources yet</h2>
            <p className="mt-1 max-w-md text-sm text-slate-500">
              Create your first laboratory or equipment resource to make it available for reservations.
            </p>
            <Button
              className="mt-4"
              onClick={() => {
                setFormErrorState(null);
                setFormDialog({ isOpen: true, mode: 'create', resource: null });
              }}
            >
              <Plus className="h-4 w-4" aria-hidden="true" />
              Create Resource
            </Button>
          </CardContent>
        </Card>
      ) : !errorMessage && filteredResources.length === 0 ? (
        <Card>
          <CardContent className="flex flex-col items-center justify-center py-14 text-center">
            <div className="mb-3 flex h-11 w-11 items-center justify-center rounded-xl bg-slate-100 text-slate-500">
              <SearchX className="h-5 w-5" aria-hidden="true" />
            </div>
            <h2 className="text-base font-semibold text-slate-900">
              No matching resources on this page
            </h2>
            <p className="mt-1 max-w-md text-sm text-slate-500">
              Adjust your search or category filter, or navigate to another page.
            </p>
            <Button variant="secondary" size="sm" onClick={handleResetFilters} className="mt-4">
              Clear filters
            </Button>
          </CardContent>
        </Card>
      ) : (
        <>
          {/* Desktop table */}
          <Card className="hidden overflow-hidden md:block">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="border-b border-slate-200 bg-slate-50 text-xs font-medium text-slate-500 uppercase">
                  <tr>
                    <th className="px-5 py-3.5">Resource</th>
                    <th className="px-5 py-3.5">Category</th>
                    <th className="px-5 py-3.5">Status</th>
                    <th className="px-5 py-3.5">Updated</th>
                    <th className="px-5 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {filteredResources.map((resource) => (
                    <tr key={resource.id} className="hover:bg-slate-50/70">
                      <td className="px-5 py-4">
                        <div className="font-medium text-slate-900">{resource.name}</div>
                        <div className="mt-0.5 line-clamp-1 max-w-md text-xs text-slate-500">
                          #{resource.id} · {resource.description || 'No description'}
                        </div>
                      </td>
                      <td className="px-5 py-4">
                        <Badge>{resource.category}</Badge>
                      </td>
                      <td className="px-5 py-4">
                        <ResourceStatusBadge status={resource.status} />
                      </td>
                      <td className="px-5 py-4 text-xs text-slate-500">
                        {formatLocalDateTime(resource.updatedAt)}
                      </td>
                      <td className="px-5 py-4 text-right">
                        <div className="inline-flex items-center gap-2">
                          <Button
                            variant="secondary"
                            size="sm"
                            onClick={() => {
                              setFormErrorState(null);
                              setFormDialog({
                                isOpen: true,
                                mode: 'edit',
                                resource,
                              });
                            }}
                          >
                            <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                            Edit
                          </Button>
                          <Button
                            variant="secondary"
                            size="sm"
                            onClick={() => {
                              setStatusErrorMessage('');
                              setStatusDialogResource(resource);
                            }}
                          >
                            <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                            Status
                          </Button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </Card>

          {/* Mobile cards */}
          <div className="space-y-3 md:hidden">
            {filteredResources.map((resource) => (
              <Card key={resource.id}>
                <CardContent className="space-y-3 p-4">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="text-xs text-slate-500">Resource #{resource.id}</p>
                      <h2 className="text-base font-semibold text-slate-900">
                        {resource.name}
                      </h2>
                    </div>
                    <ResourceStatusBadge status={resource.status} />
                  </div>

                  <div className="flex flex-wrap items-center gap-2">
                    <Badge>{resource.category}</Badge>
                    <span className="text-xs text-slate-500">
                      Updated: {formatLocalDateTime(resource.updatedAt)}
                    </span>
                  </div>

                  <p className="text-sm text-slate-600">
                    {resource.description || 'No description provided.'}
                  </p>

                  <div className="flex flex-wrap gap-2 border-t border-slate-100 pt-3">
                    <Button
                      variant="secondary"
                      size="sm"
                      onClick={() => {
                        setFormErrorState(null);
                        setFormDialog({
                          isOpen: true,
                          mode: 'edit',
                          resource,
                        });
                      }}
                    >
                      <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
                      Edit
                    </Button>
                    <Button
                      variant="secondary"
                      size="sm"
                      onClick={() => {
                        setStatusErrorMessage('');
                        setStatusDialogResource(resource);
                      }}
                    >
                      <RefreshCw className="h-3.5 w-3.5" aria-hidden="true" />
                      Change Status
                    </Button>
                  </div>
                </CardContent>
              </Card>
            ))}
          </div>

          {pageData && pageData.totalPages > 1 && (
            <div className="flex flex-col gap-3 border-t border-slate-200 pt-4 sm:flex-row sm:items-center sm:justify-between">
              <p className="text-sm text-slate-600">
                Page {pageData.page + 1} of {pageData.totalPages}
              </p>
              <div className="flex items-center gap-2">
                <Button
                  variant="secondary"
                  size="sm"
                  disabled={pageData.first || isLoading}
                  onClick={() => setPage((prev) => Math.max(0, prev - 1))}
                >
                  <ChevronLeft className="h-4 w-4" aria-hidden="true" />
                  Previous
                </Button>
                <Button
                  variant="secondary"
                  size="sm"
                  disabled={pageData.last || isLoading}
                  onClick={() => setPage((prev) => prev + 1)}
                >
                  Next
                  <ChevronRight className="h-4 w-4" aria-hidden="true" />
                </Button>
              </div>
            </div>
          )}
        </>
      )}

      <ResourceFormDialog
        isOpen={formDialog.isOpen}
        mode={formDialog.mode}
        initialResource={formDialog.resource}
        isSubmitting={isFormSubmitting}
        errorState={formErrorState}
        onSubmit={handleFormSubmit}
        onClose={() => {
          if (!isFormSubmitting) {
            setFormDialog({ isOpen: false, mode: 'create', resource: null });
            setFormErrorState(null);
          }
        }}
      />

      <ResourceStatusDialog
        resource={statusDialogResource}
        isSubmitting={isStatusSubmitting}
        errorMessage={statusErrorMessage}
        onConfirm={handleStatusConfirm}
        onClose={() => {
          if (!isStatusSubmitting) {
            setStatusDialogResource(null);
            setStatusErrorMessage('');
          }
        }}
      />
    </div>
  );
}
