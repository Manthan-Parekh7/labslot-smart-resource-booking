import axios from 'axios';

export const ACCESS_TOKEN_STORAGE_KEY = 'labslot_access_token';
export const USER_STORAGE_KEY = 'labslot_auth_user';

const API_BASE_URL =
  import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1';

const AUTH_PUBLIC_PATHS = ['/auth/login', '/auth/register'];

let unauthorizedHandler = null;

export function registerUnauthorizedHandler(handler) {
  unauthorizedHandler = handler;
}

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  headers: {
    'Content-Type': 'application/json',
  },
  timeout: 15000,
});

apiClient.interceptors.request.use((config) => {
  const requestUrl = config.url || '';
  const isAuthEndpoint = AUTH_PUBLIC_PATHS.some((path) => requestUrl.includes(path));
  const token = sessionStorage.getItem(ACCESS_TOKEN_STORAGE_KEY);
  if (token && !isAuthEndpoint) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status;
    const requestUrl = error.config?.url || '';
    const isAuthEndpoint = AUTH_PUBLIC_PATHS.some((path) => requestUrl.includes(path));

    if (status === 401 && !isAuthEndpoint && unauthorizedHandler) {
      unauthorizedHandler();
    }

    return Promise.reject(error);
  }
);

export function extractApiError(error) {
  if (!error.response) {
    return {
      status: 0,
      message: 'Unable to reach the LabSlot server. Please check that the backend is running.',
      fieldErrors: {},
    };
  }

  const data = error.response.data;
  return {
    status: error.response.status,
    message: data?.message || 'An unexpected error occurred. Please try again.',
    fieldErrors: data?.fieldErrors && typeof data.fieldErrors === 'object' ? data.fieldErrors : {},
  };
}
