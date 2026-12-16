import { apiClient } from '@/services/apiClient';

export async function getUsers(
  { page = 0, size = 20, sort = 'createdAt,desc' } = {},
  signal
) {
  const response = await apiClient.get('/users', {
    params: { page, size, sort },
    signal,
  });
  return response.data;
}

export async function getUserById(id, signal) {
  const response = await apiClient.get(`/users/${id}`, {
    signal,
  });
  return response.data;
}

export async function changeUserRole(id, role) {
  const response = await apiClient.patch(`/users/${id}/role`, { role });
  return response.data;
}

export async function updateUserStatus(id, enabled) {
  const response = await apiClient.patch(`/users/${id}/status`, { enabled });
  return response.data;
}
