import { apiClient } from '@/services/apiClient';

export async function getResources(
  { page = 0, size = 20, sort = 'createdAt,desc' } = {},
  signal
) {
  const response = await apiClient.get('/resources', {
    params: { page, size, sort },
    signal,
  });
  return response.data;
}

export async function getResourceById(id, signal) {
  const response = await apiClient.get(`/resources/${id}`, {
    signal,
  });
  return response.data;
}

export async function checkResourceAvailability(resourceId, startTime, endTime, signal) {
  const response = await apiClient.get(`/resources/${resourceId}/availability`, {
    params: { startTime, endTime },
    signal,
  });
  return response.data;
}
