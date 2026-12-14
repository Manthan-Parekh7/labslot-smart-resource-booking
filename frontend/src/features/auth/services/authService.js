import { apiClient } from '@/services/apiClient';

export async function registerStudent({ name, email, password }) {
  const response = await apiClient.post('/auth/register', {
    name,
    email,
    password,
  });
  return response.data;
}

export async function loginUser({ email, password }) {
  const response = await apiClient.post('/auth/login', {
    email,
    password,
  });
  return response.data;
}
