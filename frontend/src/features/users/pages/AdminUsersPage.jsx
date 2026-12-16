import { useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import axios from 'axios';
import {
  ArrowRight,
  ChevronLeft,
  ChevronRight,
  Loader2,
  SearchX,
  Users,
} from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Badge } from '@/components/ui/Badge';
import { Button } from '@/components/ui/Button';
import { Card, CardContent } from '@/components/ui/Card';
import { formatLocalDateTime } from '@/features/resources/utils/availabilityTime';
import { UserFilters } from '@/features/users/components/UserFilters';
import { UserRoleBadge } from '@/features/users/components/UserRoleBadge';
import { UserRoleDialog } from '@/features/users/components/UserRoleDialog';
import { UserStatusBadge } from '@/features/users/components/UserStatusBadge';
import { UserStatusDialog } from '@/features/users/components/UserStatusDialog';
import {
  changeUserRole,
  getUsers,
  updateUserStatus,
} from '@/features/users/services/userService';
import { useAuth } from '@/hooks/useAuth';
import { extractApiError } from '@/services/apiClient';

const DEFAULT_PAGE_SIZE = 20;
const DEFAULT_SORT = 'createdAt,desc';

function formatLoadError(apiError) {
  if (apiError.status === 403) {
    return 'Administrator permission is required to view and manage users.';
  }
  if (apiError.status >= 500) {
    return 'The server encountered an error while loading users. Please try again.';
  }
  return apiError.message;
}

export function AdminUsersPage() {
  const { user: currentUser } = useAuth();

  const [page, setPage] = useState(0);
  const [pageData, setPageData] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState('');
  const [refreshToken, setRefreshToken] = useState(0);
  const [successMessage, setSuccessMessage] = useState('');

  const [searchQuery, setSearchQuery] = useState('');
  const [selectedRole, setSelectedRole] = useState('ALL');
  const [selectedStatus, setSelectedStatus] = useState('ALL');

  const [roleDialogUser, setRoleDialogUser] = useState(null);
  const [isRoleSubmitting, setIsRoleSubmitting] = useState(false);
  const [roleErrorMessage, setRoleErrorMessage] = useState('');

  const [statusDialogUser, setStatusDialogUser] = useState(null);
  const [isStatusSubmitting, setIsStatusSubmitting] = useState(false);
  const [statusErrorMessage, setStatusErrorMessage] = useState('');

  useEffect(() => {
    const controller = new AbortController();

    async function loadUsers() {
      setIsLoading(true);
      setErrorMessage('');

      try {
        const data = await getUsers(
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

    loadUsers();
    return () => controller.abort();
  }, [page, refreshToken]);

  const usersOnPage = useMemo(() => pageData?.content || [], [pageData]);
  const hasActiveFilters =
    searchQuery.trim().length > 0 ||
    selectedRole !== 'ALL' ||
    selectedStatus !== 'ALL';

  const filteredUsers = useMemo(() => {
    const query = searchQuery.trim().toLowerCase();
    return usersOnPage.filter((item) => {
      if (selectedRole !== 'ALL' && item.role !== selectedRole) {
        return false;
      }
      if (selectedStatus === 'ENABLED' && !item.enabled) {
        return false;
      }
      if (selectedStatus === 'DISABLED' && item.enabled) {
        return false;
      }
      if (!query) {
        return true;
      }
      const idStr = String(item.id ?? '');
      const nameStr = (item.name || '').toLowerCase();
      const emailStr = (item.email || '').toLowerCase();
      return (
        idStr.includes(query) ||
        nameStr.includes(query) ||
        emailStr.includes(query)
      );
    });
  }, [usersOnPage, searchQuery, selectedRole, selectedStatus]);

  const handleResetFilters = () => {
    setSearchQuery('');
    setSelectedRole('ALL');
    setSelectedStatus('ALL');
  };

  const handleConfirmRoleChange = async (newRole) => {
    if (!roleDialogUser || isRoleSubmitting) {
      return;
    }

    setIsRoleSubmitting(true);
    setRoleErrorMessage('');
    setSuccessMessage('');

    try {
      const updated = await changeUserRole(roleDialogUser.id, newRole);
      setSuccessMessage(`Updated ${updated.name}'s role to ${updated.role}.`);
      setRoleDialogUser(null);
      setRefreshToken((prev) => prev + 1);
    } catch (error) {
      const apiError = extractApiError(error);
      setRoleErrorMessage(apiError.message);
    } finally {
      setIsRoleSubmitting(false);
    }
  };

  const handleConfirmStatusChange = async (enabled) => {
    if (!statusDialogUser || isStatusSubmitting) {
      return;
    }

    setIsStatusSubmitting(true);
    setStatusErrorMessage('');
    setSuccessMessage('');

    try {
      const updated = await updateUserStatus(statusDialogUser.id, enabled);
      setSuccessMessage(
        `${updated.name}'s account has been ${updated.enabled ? 'enabled' : 'disabled'}.`
      );
      setStatusDialogUser(null);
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
      <div className="flex flex-col gap-2 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900">
            Users
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            View registered university accounts, manage roles, and enable or disable access.
          </p>
        </div>
        {pageData && (
          <p className="text-sm font-medium text-slate-600">
            {hasActiveFilters
              ? `Showing ${filteredUsers.length} of ${usersOnPage.length} on this page (${pageData.totalElements} total)`
              : `${pageData.totalElements} ${pageData.totalElements === 1 ? 'user' : 'users'} total`}
          </p>
        )}
      </div>

      {successMessage && (
        <Alert variant="success" title="User updated">
          {successMessage}
        </Alert>
      )}

      <UserFilters
        searchQuery={searchQuery}
        onSearchChange={setSearchQuery}
        selectedRole={selectedRole}
        onRoleChange={setSelectedRole}
        selectedStatus={selectedStatus}
        onStatusChange={setSelectedStatus}
        onReset={handleResetFilters}
        hasActiveFilters={hasActiveFilters}
      />

      {errorMessage && (
        <Alert variant="error" title="Unable to load users">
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
            <span>Loading users...</span>
          </CardContent>
        </Card>
      ) : !errorMessage && usersOnPage.length === 0 ? (
        <Card>
          <CardContent className="flex flex-col items-center justify-center py-14 text-center">
            <div className="mb-3 flex h-11 w-11 items-center justify-center rounded-xl bg-slate-100 text-slate-500">
              <Users className="h-5 w-5" aria-hidden="true" />
            </div>
            <h2 className="text-base font-semibold text-slate-900">No users found</h2>
            <p className="mt-1 max-w-md text-sm text-slate-500">
              No user accounts are registered in the system.
            </p>
          </CardContent>
        </Card>
      ) : !errorMessage && filteredUsers.length === 0 ? (
        <Card>
          <CardContent className="flex flex-col items-center justify-center py-14 text-center">
            <div className="mb-3 flex h-11 w-11 items-center justify-center rounded-xl bg-slate-100 text-slate-500">
              <SearchX className="h-5 w-5" aria-hidden="true" />
            </div>
            <h2 className="text-base font-semibold text-slate-900">
              No matching users on this page
            </h2>
            <p className="mt-1 max-w-md text-sm text-slate-500">
              Adjust your search or filters, or navigate to another page.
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
                    <th className="px-5 py-3.5">User</th>
                    <th className="px-5 py-3.5">Role</th>
                    <th className="px-5 py-3.5">Status</th>
                    <th className="px-5 py-3.5">Created</th>
                    <th className="px-5 py-3.5 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {filteredUsers.map((item) => {
                    const isSelf = currentUser?.id === item.id;
                    return (
                      <tr key={item.id} className="hover:bg-slate-50/70">
                        <td className="px-5 py-4">
                          <div className="flex items-center gap-2">
                            <span className="font-medium text-slate-900">{item.name}</span>
                            {isSelf && <Badge>You</Badge>}
                          </div>
                          <div className="mt-0.5 text-xs text-slate-500">
                            #{item.id} · {item.email}
                          </div>
                        </td>
                        <td className="px-5 py-4">
                          <UserRoleBadge role={item.role} />
                        </td>
                        <td className="px-5 py-4">
                          <UserStatusBadge enabled={item.enabled} />
                        </td>
                        <td className="px-5 py-4 text-xs text-slate-500">
                          {formatLocalDateTime(item.createdAt)}
                        </td>
                        <td className="px-5 py-4 text-right">
                          <div className="inline-flex items-center gap-2">
                            <Link to={`/admin/users/${item.id}`}>
                              <Button variant="secondary" size="sm">
                                Details
                              </Button>
                            </Link>
                            {!isSelf && (
                              <>
                                <Button
                                  variant="secondary"
                                  size="sm"
                                  onClick={() => {
                                    setRoleErrorMessage('');
                                    setRoleDialogUser(item);
                                  }}
                                >
                                  Role
                                </Button>
                                <Button
                                  variant="secondary"
                                  size="sm"
                                  className={
                                    item.enabled
                                      ? 'border-red-200 text-red-700 hover:bg-red-50'
                                      : 'border-emerald-200 text-emerald-700 hover:bg-emerald-50'
                                  }
                                  onClick={() => {
                                    setStatusErrorMessage('');
                                    setStatusDialogUser(item);
                                  }}
                                >
                                  {item.enabled ? 'Disable' : 'Enable'}
                                </Button>
                              </>
                            )}
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          </Card>

          {/* Mobile cards */}
          <div className="space-y-3 md:hidden">
            {filteredUsers.map((item) => {
              const isSelf = currentUser?.id === item.id;
              return (
                <Card key={item.id}>
                  <CardContent className="space-y-3 p-4">
                    <div className="flex items-start justify-between gap-2">
                      <div>
                        <div className="flex items-center gap-2">
                          <h2 className="text-base font-semibold text-slate-900">
                            {item.name}
                          </h2>
                          {isSelf && <Badge>You</Badge>}
                        </div>
                        <p className="text-xs text-slate-500">
                          #{item.id} · {item.email}
                        </p>
                      </div>
                      <UserStatusBadge enabled={item.enabled} />
                    </div>

                    <div className="flex flex-wrap items-center gap-2">
                      <UserRoleBadge role={item.role} />
                      <span className="text-xs text-slate-500">
                        Created: {formatLocalDateTime(item.createdAt)}
                      </span>
                    </div>

                    <div className="flex flex-wrap gap-2 border-t border-slate-100 pt-3">
                      <Link to={`/admin/users/${item.id}`}>
                        <Button variant="secondary" size="sm">
                          View Details
                          <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
                        </Button>
                      </Link>
                      {!isSelf && (
                        <>
                          <Button
                            variant="secondary"
                            size="sm"
                            onClick={() => {
                              setRoleErrorMessage('');
                              setRoleDialogUser(item);
                            }}
                          >
                            Change Role
                          </Button>
                          <Button
                            variant="secondary"
                            size="sm"
                            className={
                              item.enabled
                                ? 'border-red-200 text-red-700 hover:bg-red-50'
                                : 'border-emerald-200 text-emerald-700 hover:bg-emerald-50'
                            }
                            onClick={() => {
                              setStatusErrorMessage('');
                              setStatusDialogUser(item);
                            }}
                          >
                            {item.enabled ? 'Disable' : 'Enable'}
                          </Button>
                        </>
                      )}
                    </div>
                  </CardContent>
                </Card>
              );
            })}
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

      <UserRoleDialog
        user={roleDialogUser}
        isSubmitting={isRoleSubmitting}
        errorMessage={roleErrorMessage}
        onConfirm={handleConfirmRoleChange}
        onClose={() => {
          if (!isRoleSubmitting) {
            setRoleDialogUser(null);
            setRoleErrorMessage('');
          }
        }}
      />

      <UserStatusDialog
        user={statusDialogUser}
        isSubmitting={isStatusSubmitting}
        errorMessage={statusErrorMessage}
        onConfirm={handleConfirmStatusChange}
        onClose={() => {
          if (!isStatusSubmitting) {
            setStatusDialogUser(null);
            setStatusErrorMessage('');
          }
        }}
      />
    </div>
  );
}
