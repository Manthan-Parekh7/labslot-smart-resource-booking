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

export async function createResource({ name, category, description }, signal) {
  const response = await apiClient.post(
    '/resources',
    { name, category, description },
    { signal }
  );
  return response.data;
}

export async function updateResource(id, { name, category, description }, signal) {
  const response = await apiClient.put(
    `/resources/${id}`,
    { name, category, description },
    { signal }
  );
  return response.data;
}

export async function updateResourceStatus(id, status, signal) {
  const response = await apiClient.patch(
    `/resources/${id}/status`,
    { status },
    { signal }
  );
  return response.data;
}
