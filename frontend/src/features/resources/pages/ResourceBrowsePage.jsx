import { useEffect, useMemo, useState } from 'react';
import axios from 'axios';
import { Boxes, ChevronLeft, ChevronRight, Loader2, SearchX } from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Button } from '@/components/ui/Button';
import { Card, CardContent } from '@/components/ui/Card';
import { ResourceCard } from '@/features/resources/components/ResourceCard';
import { ResourceFilters } from '@/features/resources/components/ResourceFilters';
import { getResources } from '@/features/resources/services/resourceService';
import { extractApiError } from '@/services/apiClient';

const DEFAULT_PAGE_SIZE = 20;
const DEFAULT_SORT = 'createdAt,desc';

function formatErrorMessage(apiError) {
  if (apiError.status === 403) {
    return 'You do not have permission to view these resources.';
  }
  if (apiError.status >= 500) {
    return 'The server encountered an error while loading resources. Please try again.';
  }
  return apiError.message;
}

export function ResourceBrowsePage() {
  const [page, setPage] = useState(0);
  const [pageData, setPageData] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState('');
  const [retryToken, setRetryToken] = useState(0);

  const [searchQuery, setSearchQuery] = useState('');
  const [selectedCategory, setSelectedCategory] = useState('ALL');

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
        setErrorMessage(formatErrorMessage(apiError));
      } finally {
        if (!controller.signal.aborted) {
          setIsLoading(false);
        }
      }
    }

    loadResources();
    return () => controller.abort();
  }, [page, retryToken]);

  const resourcesOnPage = useMemo(() => pageData?.content || [], [pageData]);

  const hasActiveFilters = searchQuery.trim().length > 0 || selectedCategory !== 'ALL';

  const filteredResources = useMemo(() => {
    const normalizedQuery = searchQuery.trim().toLowerCase();
    return resourcesOnPage.filter((resource) => {
      const matchesCategory =
        selectedCategory === 'ALL' || resource.category === selectedCategory;
      const matchesSearch =
        !normalizedQuery ||
        (resource.name && resource.name.toLowerCase().includes(normalizedQuery));
      return matchesCategory && matchesSearch;
    });
  }, [resourcesOnPage, searchQuery, selectedCategory]);

  const handleResetFilters = () => {
    setSearchQuery('');
    setSelectedCategory('ALL');
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-2 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900">
            Browse Resources
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            Discover university laboratories, equipment, and shared facilities available in LabSlot.
          </p>
        </div>
        {pageData && (
          <p className="text-sm font-medium text-slate-600">
            {hasActiveFilters
              ? `Showing ${filteredResources.length} of ${resourcesOnPage.length} on this page (${pageData.totalElements} total)`
              : `${pageData.totalElements} ${pageData.totalElements === 1 ? 'resource' : 'resources'} total`}
          </p>
        )}
      </div>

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
              onClick={() => setRetryToken((prev) => prev + 1)}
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
            <h2 className="text-base font-semibold text-slate-900">No resources available</h2>
            <p className="mt-1 max-w-md text-sm text-slate-500">
              There are currently no resources registered for your view.
            </p>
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
              Try adjusting your search term or category filter, or navigate to another page.
            </p>
            <Button
              variant="secondary"
              size="sm"
              onClick={handleResetFilters}
              className="mt-4"
            >
              Clear filters
            </Button>
          </CardContent>
        </Card>
      ) : (
        <>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {filteredResources.map((resource) => (
              <ResourceCard key={resource.id} resource={resource} />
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
    </div>
  );
}
