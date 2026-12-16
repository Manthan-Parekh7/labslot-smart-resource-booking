import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import axios from 'axios';
import { ArrowLeft, Loader2 } from 'lucide-react';
import { Alert } from '@/components/ui/Alert';
import { Badge } from '@/components/ui/Badge';
import { Button } from '@/components/ui/Button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/Card';
import { formatLocalDateTime } from '@/features/resources/utils/availabilityTime';
import { UserRoleBadge } from '@/features/users/components/UserRoleBadge';
import { UserRoleDialog } from '@/features/users/components/UserRoleDialog';
import { UserStatusBadge } from '@/features/users/components/UserStatusBadge';
import { UserStatusDialog } from '@/features/users/components/UserStatusDialog';
import {
  changeUserRole,
  getUserById,
  updateUserStatus,
} from '@/features/users/services/userService';
import { useAuth } from '@/hooks/useAuth';
import { extractApiError } from '@/services/apiClient';

export function AdminUserDetailsPage() {
  const { id } = useParams();
  const { user: currentUser } = useAuth();

  const [targetUser, setTargetUser] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorState, setErrorState] = useState(null);
  const [retryToken, setRetryToken] = useState(0);
  const [successMessage, setSuccessMessage] = useState('');

  const [isRoleDialogOpen, setIsRoleDialogOpen] = useState(false);
  const [isRoleSubmitting, setIsRoleSubmitting] = useState(false);
  const [roleErrorMessage, setRoleErrorMessage] = useState('');

  const [isStatusDialogOpen, setIsStatusDialogOpen] = useState(false);
  const [isStatusSubmitting, setIsStatusSubmitting] = useState(false);
  const [statusErrorMessage, setStatusErrorMessage] = useState('');

  useEffect(() => {
    const controller = new AbortController();

    async function loadUser() {
      setIsLoading(true);
      setErrorState(null);

      try {
        const data = await getUserById(id, controller.signal);
        setTargetUser(data);
      } catch (error) {
        if (axios.isCancel(error) || error.name === 'CanceledError') {
          return;
        }
        const apiError = extractApiError(error);
        if (apiError.status === 404) {
          setErrorState({
            notFound: true,
            message: 'The requested user account could not be found.',
          });
        } else if (apiError.status === 403) {
          setErrorState({
            notFound: false,
            message: 'Administrator permission is required to view user details.',
          });
        } else if (apiError.status >= 500) {
          setErrorState({
            notFound: false,
            message: 'The server encountered an error while loading this user.',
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

    loadUser();
    return () => controller.abort();
  }, [id, retryToken]);

  const handleConfirmRoleChange = async (newRole) => {
    if (!targetUser || isRoleSubmitting) {
      return;
    }

    setIsRoleSubmitting(true);
    setRoleErrorMessage('');
    setSuccessMessage('');

    try {
      const updated = await changeUserRole(targetUser.id, newRole);
      setTargetUser(updated);
      setIsRoleDialogOpen(false);
      setSuccessMessage(`Updated ${updated.name}'s role to ${updated.role}.`);
    } catch (error) {
      const apiError = extractApiError(error);
      setRoleErrorMessage(apiError.message);
    } finally {
      setIsRoleSubmitting(false);
    }
  };

  const handleConfirmStatusChange = async (enabled) => {
    if (!targetUser || isStatusSubmitting) {
      return;
    }

    setIsStatusSubmitting(true);
    setStatusErrorMessage('');
    setSuccessMessage('');

    try {
      const updated = await updateUserStatus(targetUser.id, enabled);
      setTargetUser(updated);
      setIsStatusDialogOpen(false);
      setSuccessMessage(
        `${updated.name}'s account has been ${updated.enabled ? 'enabled' : 'disabled'}.`
      );
    } catch (error) {
      const apiError = extractApiError(error);
      setStatusErrorMessage(apiError.message);
    } finally {
      setIsStatusSubmitting(false);
    }
  };

  const isSelf = Boolean(targetUser && currentUser?.id === targetUser.id);

  return (
    <div className="space-y-6">
      <div>
        <Link
          to="/admin/users"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-600 transition-colors hover:text-slate-900"
        >
          <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          Back to Users
        </Link>
      </div>

      {successMessage && (
        <Alert variant="success" title="User updated">
          {successMessage}
        </Alert>
      )}

      {isLoading ? (
        <Card>
          <CardContent className="flex items-center justify-center gap-3 py-14 text-sm text-slate-500">
            <Loader2 className="h-5 w-5 animate-spin text-indigo-600" aria-hidden="true" />
            <span>Loading user details...</span>
          </CardContent>
        </Card>
      ) : errorState ? (
        <Card>
          <CardHeader>
            <CardTitle>
              {errorState.notFound ? 'User not found' : 'Unable to load user'}
            </CardTitle>
            <CardDescription>{errorState.message}</CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            {!errorState.notFound && <Alert variant="error">{errorState.message}</Alert>}
            <div className="flex flex-wrap gap-3">
              <Link to="/admin/users">
                <Button variant="secondary">Return to Users</Button>
              </Link>
              {!errorState.notFound && (
                <Button onClick={() => setRetryToken((prev) => prev + 1)}>
                  Try again
                </Button>
              )}
            </div>
          </CardContent>
        </Card>
      ) : targetUser ? (
        <Card>
          <CardHeader className="space-y-4">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
              <div className="space-y-2">
                <div className="flex flex-wrap items-center gap-2">
                  <UserRoleBadge role={targetUser.role} />
                  <UserStatusBadge enabled={targetUser.enabled} />
                  {isSelf && <Badge>Current account</Badge>}
                </div>
                <CardTitle className="text-2xl">{targetUser.name}</CardTitle>
                <CardDescription>{targetUser.email}</CardDescription>
              </div>

              {!isSelf && (
                <div className="flex flex-wrap gap-2">
                  <Button
                    variant="secondary"
                    onClick={() => {
                      setRoleErrorMessage('');
                      setIsRoleDialogOpen(true);
                    }}
                  >
                    Change Role
                  </Button>
                  <Button
                    variant="secondary"
                    className={
                      targetUser.enabled
                        ? 'border-red-200 text-red-700 hover:bg-red-50'
                        : 'border-emerald-200 text-emerald-700 hover:bg-emerald-50'
                    }
                    onClick={() => {
                      setStatusErrorMessage('');
                      setIsStatusDialogOpen(true);
                    }}
                  >
                    {targetUser.enabled ? 'Disable Account' : 'Enable Account'}
                  </Button>
                </div>
              )}
            </div>
          </CardHeader>

          <CardContent className="space-y-6">
            <dl className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">User ID</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">#{targetUser.id}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Name</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{targetUser.name}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Email</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{targetUser.email}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Role</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">{targetUser.role}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Account Status</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">
                  {targetUser.enabled ? 'Enabled' : 'Disabled'}
                </dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-slate-500 uppercase">Created</dt>
                <dd className="mt-1 text-sm font-medium text-slate-900">
                  {formatLocalDateTime(targetUser.createdAt)}
                </dd>
              </div>
            </dl>
          </CardContent>
        </Card>
      ) : null}

      <UserRoleDialog
        user={isRoleDialogOpen ? targetUser : null}
        isSubmitting={isRoleSubmitting}
        errorMessage={roleErrorMessage}
        onConfirm={handleConfirmRoleChange}
        onClose={() => {
          if (!isRoleSubmitting) {
            setIsRoleDialogOpen(false);
            setRoleErrorMessage('');
          }
        }}
      />

      <UserStatusDialog
        user={isStatusDialogOpen ? targetUser : null}
        isSubmitting={isStatusSubmitting}
        errorMessage={statusErrorMessage}
        onConfirm={handleConfirmStatusChange}
        onClose={() => {
          if (!isStatusSubmitting) {
            setIsStatusDialogOpen(false);
            setStatusErrorMessage('');
          }
        }}
      />
    </div>
  );
}
